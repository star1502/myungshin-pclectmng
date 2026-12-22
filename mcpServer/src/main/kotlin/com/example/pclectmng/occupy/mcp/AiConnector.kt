package com.example.pclectmng.occupy.mcp

import com.example.pclectmng.occupy.DTO.AiApp
import com.example.pclectmng.occupy.DTO.AiConnectionDTO
import com.example.pclectmng.occupy.DTO.AiConnectionState
import com.example.pclectmng.occupy.api.AiConnections
import com.example.pclectmng.occupy.api.ApiError
import com.example.pclectmng.occupy.api.ApiException
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.nio.file.attribute.PosixFilePermissions

/** AI 앱의 설정에 적는 서버 이름 */
internal const val SERVER_NAME = "pclectmng"

/** 데스크톱 앱의 실행 파일을 MCP 서버로 실행하는 인자 */
const val MCP_ARGUMENT = "--mcp"

/**
 * AI 앱의 설정 파일에 이 프로그램을 MCP 서버로 적거나 지운다. AI 앱에서는 다시 켤 때 설정을 읽어 [command]를 실행한다.
 *
 * 다른 프로그램의 설정이므로 우리 항목만 바꾼다. 형식을 알 수 없는 파일은 고치지 않고 실패로 알린다.
 */
class AiConnector(
    private val command: List<String>,
    private val home: Path = Path.of(System.getProperty("user.home")),
    private val env: Map<String, String> = System.getenv(),
    private val os: String = System.getProperty("os.name"),
) : AiConnections {

    override fun all() = AiApp.entries.map { AiConnectionDTO(it, state(it)) }

    override fun connect(app: AiApp) = change(app) { it.connected(command) }

    override fun disconnect(app: AiApp) = change(app) { it.disconnected() }

    private fun state(app: AiApp): AiConnectionState {
        val file = configFile(app)
        if (!Files.isDirectory(file.parent)) return AiConnectionState.NOT_INSTALLED
        // 읽지 못하는 설정은 연결 안 됨으로 보이고, 연결할 때 까닭을 알린다.
        return runCatching { config(app, file).state(command) }.getOrDefault(AiConnectionState.DISCONNECTED)
    }

    private fun change(app: AiApp, edit: (AiConfig) -> String) {
        val file = configFile(app)
        if (!Files.isDirectory(file.parent)) fail("이 컴퓨터에서 ${app.label} 앱을 찾지 못했습니다. 앱을 설치하고 한 번 실행한 뒤 다시 시도하세요.")
        try {
            write(file, edit(config(app, file)))
        } catch (e: UnknownConfig) {
            fail("${app.label}의 연결 설정을 변경하지 못했습니다. 설정 파일의 형식을 확인할 수 없습니다. $ASK 설정 파일 경로: $file", e)
        } catch (e: IOException) {
            fail("${app.label}의 연결 설정을 저장하지 못했습니다. ${app.label}를 종료하고 다시 시도하세요. 같은 문제가 반복되면 $ASK 설정 파일 경로: $file", e)
        }
    }

    private fun config(app: AiApp, file: Path): AiConfig {
        val text = if (Files.exists(file)) Files.readString(file) else ""
        return if (app == AiApp.CHATGPT) TomlConfig(text) else JsonConfig(text)
    }

    internal fun configFile(app: AiApp): Path = when (app) {
        AiApp.CLAUDE -> claudeFolder().resolve("claude_desktop_config.json")
        AiApp.ANTIGRAVITY -> home.resolve(".gemini/config/mcp_config.json")
        // ChatGPT 데스크톱 앱의 설정은 Codex와 같은 파일에 있다.
        AiApp.CHATGPT -> (env["CODEX_HOME"]?.let(Path::of) ?: home.resolve(".codex")).resolve("config.toml")
    }

    private fun claudeFolder(): Path = when {
        os.startsWith("Mac") -> home.resolve("Library/Application Support/Claude")
        os.startsWith("Windows") -> storeFolder() ?: (env["APPDATA"]?.let(Path::of) ?: home.resolve("AppData/Roaming")).resolve("Claude")
        else -> home.resolve(".config/Claude")
    }

    /** Windows에서 스토어 방식(MSIX)으로 설치한 Claude에서는 %APPDATA% 대신 앱마다 따로 있는 폴더의 설정이 읽힌다. */
    private fun storeFolder(): Path? {
        val packages = (env["LOCALAPPDATA"]?.let(Path::of) ?: home.resolve("AppData/Local")).resolve("Packages")
        if (!Files.isDirectory(packages)) return null
        return Files.newDirectoryStream(packages, "Claude_*").use { found -> found.map { it.resolve("LocalCache/Roaming/Claude") }.firstOrNull(Files::isDirectory) }
    }

    /** 쓰다 만 설정이 남지 않도록 옆에 다 적은 뒤 바꿔 놓는다. 파일 권한과 바로 가기(심볼릭 링크)는 그대로 둔다. */
    private fun write(file: Path, text: String) {
        val target = if (Files.exists(file)) file.toRealPath() else file
        val draft = target.resolveSibling("${target.fileName}.$SERVER_NAME.tmp")
        try {
            Files.deleteIfExists(draft)
            if ("posix" in target.fileSystem.supportedFileAttributeViews()) {
                val permissions = if (Files.exists(target)) Files.getPosixFilePermissions(target) else PosixFilePermissions.fromString("rw-------")
                Files.createFile(draft, PosixFilePermissions.asFileAttribute(permissions))
            }
            Files.writeString(draft, text)
            Files.move(draft, target, REPLACE_EXISTING, ATOMIC_MOVE)
        } finally {
            Files.deleteIfExists(draft)
        }
    }

    private fun fail(message: String, cause: Throwable? = null): Nothing = throw ApiException(ApiError.FAILED, message, cause)

    companion object {
        private const val ASK = "프로그램 담당자에게 이 문구를 전달하세요."

        /**
         * 지금 실행 중인 프로그램을 MCP 서버로 실행하는 명령. 배포본이면 그 실행 파일이고,
         * Gradle로 실행한 개발 중인 앱이면 같은 클래스 경로로 [mainClass]를 실행하는 java 명령이다.
         */
        fun thisProgram(mainClass: String): List<String> = System.getProperty("jpackage.app-path")?.let { listOf(it, MCP_ARGUMENT) } ?: listOf(
            Path.of(System.getProperty("java.home"), "bin", "java").toString(),
            "--enable-native-access=ALL-UNNAMED", "-cp", System.getProperty("java.class.path"), mainClass, MCP_ARGUMENT,
        )
    }
}

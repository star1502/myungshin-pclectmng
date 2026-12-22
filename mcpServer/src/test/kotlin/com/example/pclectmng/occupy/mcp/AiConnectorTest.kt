package com.example.pclectmng.occupy.mcp

import com.example.pclectmng.occupy.DTO.AiApp
import com.example.pclectmng.occupy.DTO.AiConnectionState.CONNECTED
import com.example.pclectmng.occupy.DTO.AiConnectionState.DISCONNECTED
import com.example.pclectmng.occupy.DTO.AiConnectionState.NOT_INSTALLED
import com.example.pclectmng.occupy.DTO.AiConnectionState.OUTDATED
import com.example.pclectmng.occupy.api.ApiException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/** AI 앱의 설정에서 우리 항목만 바꾸는지. 실제 설정은 건드리지 않고 임시 폴더에서 확인한다. */
class AiConnectorTest {
    private val home: Path = Files.createTempDirectory("pclectmng-ai")
    private val command = listOf("""C:\강의실 앱\pclectmng.exe""", MCP_ARGUMENT)

    @AfterTest
    fun tearDown() {
        home.toFile().deleteRecursively()
    }

    private fun connector(command: List<String> = this.command, os: String = "Mac OS X", env: Map<String, String> = emptyMap()) = AiConnector(command, home, env, os)
    private fun AiConnector.state(app: AiApp) = all().single { it.app == app }.state
    private fun file(app: AiApp, text: String): Path = connector().configFile(app).also { Files.createDirectories(it.parent); Files.writeString(it, text) }

    @Test
    fun connectsAndDisconnectsEveryApp() {
        val ai = connector()
        for (app in AiApp.entries) {
            assertEquals(NOT_INSTALLED, ai.state(app))
            assertFailsWith<ApiException> { ai.connect(app) }
            Files.createDirectories(ai.configFile(app).parent)
            assertEquals(DISCONNECTED, ai.state(app))
            ai.connect(app)
            assertEquals(CONNECTED, ai.state(app))
            assertEquals(OUTDATED, connector(listOf("/옮긴 곳/pclectmng", MCP_ARGUMENT)).state(app))
            ai.connect(app)
            ai.disconnect(app)
            assertEquals(DISCONNECTED, ai.state(app))
        }
    }

    @Test
    fun keepsTheOtherJsonSettings() {
        val before = """{"preferences":{"크기":1.5,"큰 수":12345678901234567890},"mcpServers":{"other":{"command":"x"},"pclectmng":{"command":"old","disabled":true,"env":{"A":"1"}}}}"""
        val file = file(AiApp.CLAUDE, before)
        assertEquals(OUTDATED, connector().state(AiApp.CLAUDE))
        connector().connect(AiApp.CLAUDE)
        val after = Json.parseToJsonElement(Files.readString(file)).jsonObject
        assertEquals(Json.parseToJsonElement(before).jsonObject["preferences"], after["preferences"])
        assertEquals("""{"command":"C:\\강의실 앱\\pclectmng.exe","env":{"A":"1"},"args":["--mcp"]}""", after.getValue("mcpServers").jsonObject["pclectmng"].toString())
        connector().disconnect(AiApp.CLAUDE)
        assertEquals("""{"other":{"command":"x"}}""", Json.parseToJsonElement(Files.readString(file)).jsonObject["mcpServers"].toString())
    }

    @Test
    fun keepsTheOtherTomlLines() {
        val before = "model = \"a\" # 주석\n\n[mcp_servers.other]\ncommand = \"x\"\nargs = [\n  \"y\",\n]\n\n# 아래는 프로젝트\n[projects.\"/a\"]\ntrust_level = \"trusted\"\n"
        val file = file(AiApp.CHATGPT, before)
        connector().connect(AiApp.CHATGPT)
        val ours = "\n[mcp_servers.pclectmng]\ncommand = \"C:\\\\강의실 앱\\\\pclectmng.exe\"\nargs = [\"--mcp\"]\nstartup_timeout_sec = 30\n"
        assertEquals(before + ours, Files.readString(file))

        // 사용자가 끈 연결은 다시 연결하면 켜지고, 딸린 표는 남는다. 해제하면 모두 지운다.
        Files.writeString(file, "$before\n[mcp_servers.pclectmng]\ncommand = \"old\"\nenabled = false\n\n[mcp_servers.pclectmng.tools.review_booking]\napproval_mode = \"approve\"\n")
        assertEquals(OUTDATED, connector().state(AiApp.CHATGPT))
        connector().connect(AiApp.CHATGPT)
        assertEquals(CONNECTED, connector().state(AiApp.CHATGPT))
        assertContains(Files.readString(file), "approval_mode")
        connector().disconnect(AiApp.CHATGPT)
        assertEquals(before, Files.readString(file).trimEnd() + "\n")
    }

    @Test
    fun leavesFilesItCannotReadAlone() {
        for ((app, text) in listOf(AiApp.CLAUDE to "{ 깨진", AiApp.ANTIGRAVITY to "[]", AiApp.CHATGPT to "mcp_servers = { other = { command = \"x\" } }\n", AiApp.CHATGPT to "[mcp_servers]\npclectmng = { command = \"x\" }\n")) {
            val file = file(app, text)
            assertContains(assertFailsWith<ApiException> { connector().connect(app) }.message, file.toString())
            assertEquals(text, Files.readString(file))
            assertEquals(1, Files.list(file.parent).use { it.count() }, "임시 파일이 남지 않는다")
        }
    }

    @Test
    fun keepsPermissionsAndLinks() {
        val real = home.resolve("real.toml")
        Files.writeString(real, "")
        Files.setPosixFilePermissions(real, PosixFilePermissions.fromString("rw-------"))
        val link = connector().configFile(AiApp.CHATGPT)
        Files.createDirectories(link.parent)
        Files.createSymbolicLink(link, real)
        connector().connect(AiApp.CHATGPT)
        assertEquals(true, Files.isSymbolicLink(link))
        assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(real)))
        assertContains(Files.readString(real), "pclectmng")
    }

    @Test
    fun findsClaudeOnWindows() {
        val env = mapOf("APPDATA" to "$home/Roaming", "LOCALAPPDATA" to "$home/Local")
        val windows = connector(os = "Windows 11", env = env)
        assertEquals(home.resolve("Roaming/Claude/claude_desktop_config.json"), windows.configFile(AiApp.CLAUDE))
        val store = Files.createDirectories(home.resolve("Local/Packages/Claude_abc/LocalCache/Roaming/Claude"))
        assertEquals(store.resolve("claude_desktop_config.json"), windows.configFile(AiApp.CLAUDE))
    }
}

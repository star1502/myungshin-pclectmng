사소한거 정책 하나하나 문서화해둬야겠음
AI가 자의적으로 정해버려서 내가 놓쳐버리는것들이 많음

This is a Kotlin Multiplatform project targeting Desktop (JVM).

* [/shared](./shared/src) is for code that will be shared across your Compose Multiplatform applications.
  It contains several subfolders:
    - [commonMain](./shared/src/commonMain/kotlin) is for code that’s common for all targets.
    - Other folders are for Kotlin code that will be compiled for only the platform indicated in the folder name.
      For example, if you want to use Apple’s CoreCrypto for the iOS part of your Kotlin app,
      the [iosMain](./shared/src/iosMain/kotlin) folder would be the right place for such calls.
      Similarly, if you want to edit the Desktop (JVM) specific part, the [jvmMain](./shared/src/jvmMain/kotlin)
      folder is the appropriate location.

### Running the apps

Use the run configurations provided by the run widget in your IDE's toolbar. You can also use these commands and
options:

- Desktop app:
    - Hot reload: `./gradlew :desktopApp:hotRun --auto`
    - Standard run: `./gradlew :desktopApp:run`

### Running tests

Use the run button in your IDE's editor gutter, or run tests using Gradle tasks:

- Desktop tests: `./gradlew :shared:jvmTest`

### Windows Portable 빌드·서명

Windows PC에서 저장소 루트를 열고 실행한다. (jpackage 는 다른 OS 용으로 빌드하지 못해서 Mac 에서는 만들 수 없다)

```powershell
powershell -ExecutionPolicy Bypass -File scripts\package-windows.ps1 -CertThumbprint <인증서 지문>
```

- 결과: `desktopApp\build\portable\pclectmng-<버전>-win-x64.zip` — 풀면 `pclectmng\pclectmng.exe` 로 바로 실행된다.
- 준비물: JDK 17 이상(`JAVA_HOME`), Windows SDK 의 signtool, 코드 서명 인증서(USB 토큰이면 꽂아 둔다).
- 서명 없이 시험해 보려면 `-SkipSign` (파일 이름에 `-unsigned` 가 붙는다).
- 스크립트는 빌드 → 서명이 없는 exe/dll 에 서명·타임스탬프 → 서명 확인 → zip 순서로 진행한다.
- 버전은 `desktopApp/build.gradle.kts` 의 `packageVersion`, exe 아이콘은 `desktopApp/icons/app.ico` 를 쓴다.
- 최근 파일 목록은 PC 의 레지스트리(`HKCU\Software\JavaSoft\Prefs\pclectmng`)에 남아서 폴더를 옮겨도 따라가지 않는다.
- 같은 사용자 계정에서는 한 번에 하나만 실행된다. 이미 실행 중이면 알림 창만 띄우고 끝난다. 잠금 파일은 임시 폴더의
  `pclectmng-<사용자 이름>.lock`(Windows는 `%TEMP%` 아래)이다. 프로그램이 강제로 끝나도 운영체제가 잠금을 풀므로
  이 파일을 지울 필요는 없다.

Windows PC 가 없으면 GitHub Actions 의 **Windows Portable** 워크플로(`.github/workflows/windows-portable.yml`)로
서명 없는 zip 을 만들 수 있다.

- 시험 빌드: Actions 탭에서 Windows Portable → Run workflow. 끝나면 실행 페이지의 Artifacts 에서 zip 을 받는다.
- 릴리스: `packageVersion` 과 같은 버전으로 `v1.0.0` 같은 태그를 푸시하면 zip 을 붙인 GitHub Release 를 만든다.
  저장소가 공개라서 릴리스 zip 은 누구나 받을 수 있다.

### 앱 아이콘

원본은 `desktopApp/icons/app.svg` (1024×1024). 바꾼 뒤 Mac 에서 아래를 실행하면 Windows(.ico)·macOS(.icns)·Linux(.png)
아이콘과 창 아이콘(`desktopApp/src/main/resources/app-icon.png`)을 모두 다시 만든다. `rsvg-convert` 가 필요하다(`brew install librsvg`).

```bash
scripts/make-icons.sh
```

---

Learn more about [Kotlin Multiplatform](https://www.jetbrains.com/help/kotlin-multiplatform-dev/get-started.html)…

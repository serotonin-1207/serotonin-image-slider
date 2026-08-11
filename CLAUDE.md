# Serotonin Image Slider — Claude 인수인계 문서

## 0. 새 대화에서 이어받을 때 (2026-08-06 기준)

**먼저 이 절만 읽고 시작해도 된다. 나머지는 필요할 때 찾아본다.**

### 지금 상태

| 항목 | 값 |
|---|---|
| 앱 버전 | `1.14.0` (versionCode 68) |
| 태블릿 설치본 | **릴리스 서명 빌드** `1.14.0` |
| 배포 완료본 | `1.13.3` — Drive 업로드·공유 링크 설정 완료 |
| 태블릿 재생 모드 | `RULES` (자동 운영) |
| 태블릿 연결 | 유선 ADB 정상 (`adb -s HA2DBA0G`) |
| 단위 테스트 | 87건 통과 |

### 바로 이어서 할 일

**1. 사용자가 제대로 된 충전기로 바꿨는지 확인한다.** 08-06 아침 사망은 커널 패닉이 아니라 **방전**이었다. `Max charging current` 가 500mA 라 슬라이드쇼를 돌리면 꽂아 두어도 배터리가 준다. 아래 「08-06 아침에 꺼진 것은…」 절을 본다.

```powershell
$adb='C:\Users\apath\AppData\Local\Android\Sdk\platform-tools\adb.exe'
& $adb -s HA2DBA0G shell "dumpsys battery | grep -E 'Max charging|status|level'"
```

`Max charging current` 가 1500000 이상이고 `status: 2`(CHARGING) 로 잡히면 충전기가 바뀐 것이다.

**2. 1.14.0 배포.** 실기기 검증까지 끝났으나 아직 Drive 에 올리지 않았다. 배포 루틴은 메모리의 [제작·배포 통합 루틴] 을 따른다.

**3. 남은 뒷정리** (급하지 않다)

- Google Drive 에 `serotonin-image-slider_update.json` 이 둘 있다. **1.13.2 짜리(`download_url` 이 빈 것)를 지운다.** 남길 것은 id `1_Hq5sfthvD0CgOaKr2D-to2ujDGdTXet`
- 네이버 블로그 발행은 **사용자 몫이다.** 도구가 `blog.naver.com` 에 닿지 못한다(tistory 는 됨). 원고는 `배포용\네이버_붙여넣기용_1.13.3.txt`, 이미지는 `배포용\스크린샷\*_공개용.png`. 발행 후 링크·해시·이미지 검토는 도와줄 수 있다
- `배포용\스크린샷` 의 **원본 두 장은 올리면 안 된다.** `01_슬라이드쇼.png` 에 아이들 얼굴이, `02_홈화면.png` 에 접속 코드·IP 가 있다. `_공개용` 만 쓴다

**태블릿이 2026-08-01 오후에 공장 초기화됐다.** 사용자가 직접 진행했고, 롬은 바꾸지 않고 같은 글로벌 빌드(`ZUI_17.0.10.231`)를 다시 깔았다.

초기화로 사라져 다시 넣어야 하는 것:

- **가족 구성원 생년월일** — 완전히 소실됐다. 기본값에 없다(개인 정보라 일부러 뺐다)
- **음악 요일별 휴식** — 월요일 `08:00~16:00` 이 걸려 있었으나 기본값은 휴식 없음이다
- **폴더 권한(SAF)** — 어떤 백업으로도 복원되지 않는다. 태블릿에서 다시 선택해야 한다

나머지 설정은 1.7.0 에서 기본값을 실제 운영값으로 확정해 둔 덕분에 손대지 않아도 된다.

**태블릿에 이제 릴리스 서명본이 깔려 있다.** 디버그 APK 로는 덮어쓸 수 없으니 검증도 `assembleRelease` 산출물로 한다. 서명이 달라 설치가 거부되며, 지우고 다시 깔면 설정이 날아간다.

### 빌드·설치 한 줄

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'; $env:ANDROID_HOME='C:\Users\apath\AppData\Local\Android\Sdk'
.\gradlew.bat testDebugUnitTest assembleDebug assembleRelease
& "$env:ANDROID_HOME\platform-tools\adb.exe" -s HA2DBA0G install -r 'app\build\outputs\apk\release\app-release.apk'
```

태블릿에 릴리스 서명본이 깔려 있으므로 **릴리스 APK 로 설치한다.** 디버그를 넣으려 하면 서명 불일치로 거부된다.

### 밤마다 꺼지던 문제 — 해결됐다 (2026-08-06 확정)

**원인은 `com.lenovo.tbengine`(UDSEngine) 의 새벽 2시 알람이었다.** 08-04 에 끈 뒤 `heartbeat.log` 가 이틀 연속 02:00 을 끊김 없이 지났다. 자세한 증거는 아래 「가장 유력한 후보」 절에 있다.

**공장 초기화하면 `com.lenovo.ota` 와 함께 이것도 다시 꺼야 한다.**

바탕에 깔린 **하드웨어 `TB365FC`(중국 내수) + 롬 `TB361FU_ROW`(글로벌)** 불일치는 그대로다. 이 조합이라 tbengine 같은 Lenovo 자체 작업이 패닉으로 이어졌다. 다른 증상이 새로 나오면 **PRC 롬 복원**이 남은 수다. 보유 이미지는 6-2절에 있다. 어떤 롬 작업이든 착수 전에 **설정 → 진단·백업 → 설정 백업 파일 저장**(또는 웹 `/settings`)으로 JSON 을 뽑아 둔다. APK 에는 설정이 들어가지 않고, 폴더 권한(SAF)은 백업으로도 복원되지 않는다.

**기각한 가설은 다시 파지 말 것:** A/B 슬롯 불일치 · OTA 자동 업데이트 · 깊은 절전 전환 · Lenovo 하드웨어 검사 끄기. 왜 기각했는지는 아래 「여기까지 오며 기각한 가설들」에 있다.

**`heartbeat.log` 가 이 문제를 푼 도구다.** 「언제 죽었는지」를 알 수 없어 몇 주를 헤맸다. 5분마다 한 줄 적는 것만으로 사망 시각·온도·충전 여부가 다 남는다. 비슷한 문제가 또 생기면 먼저 이 파일을 본다.

```
adb shell cat /sdcard/Android/data/com.serotonin.imageslider/files/diagnostics/heartbeat.log
```

### 사용자가 검토 중인 것

- 기념일 일반화(결혼기념일·제사), 사진 도착 알림을 제안해 두었다. 아직 답을 받지 못했다

### 작업할 때 지킬 것

- **설정을 새로 만들거나 바꾸면 웹 리모컨에도 똑같이 반영한다.** 사용자가 2026-08-01 에 상시 규칙으로 지시했다. 태블릿 설정 화면에만 넣고 끝내지 않는다. 순서는 `Models.kt` → `SettingsRepositoryImpl`(읽기·쓰기 양쪽) → `SettingsBackupCodec`(encode·decode 양쪽) → `SettingsScreen.kt` → `WirelessPhotoUploadServer` 의 `remoteSettingsPage` 다. 폴더 선택과 Android 권한처럼 **보안상 태블릿에서만 가능한 것**은 예외이며, 그때는 웹에 그 사실을 문구로 밝힌다

- 태블릿 재부팅·롬 플래싱은 **사용자의 명시적 승인 없이 하지 않는다**
- 태블릿에 임시 파일을 쓸 때는 `/data/local/tmp` 를 쓴다. `/sdcard` 최상단에 남기지 않는다
- 기본값을 바꾸면 `AppSettingsTest` 도 함께 고친다. **개인 정보(가족 생년월일)는 기본값에 넣지 않는다**
- PowerShell 로 소스를 고칠 때 곡선 따옴표(`‘’`)가 든 문자열은 문자열 구분자로 오인되므로 Edit 도구를 쓴다
- `Set-Content`/`Out-File` 로 기존 소스를 통째로 다시 쓰면 인코딩이 깨진다. 부분 치환은 `[IO.File]::WriteAllText` + `UTF8Encoding($false)` 를 쓴다



작성 시점: 2026-07-31 (KST)  
프로젝트 루트: `C:\python\serotonin image slider`  
Android 패키지: `com.serotonin.imageslider`

## 1. 가장 먼저 지킬 사항

- 이 폴더 전체를 Claude Code의 작업 폴더로 연다.
- 소스 파일은 UTF-8이다. PowerShell로 읽을 때는 `Get-Content -Encoding UTF8`을 사용한다.
- 현재 폴더는 Git 저장소가 아니다. 수정 전에 관련 파일을 직접 확인하고 기존 작업을 보존한다.
- 사용자의 사진·영상·음악 및 앱 설정을 삭제하지 않는다.
- 태블릿 재부팅, fastboot 진입, 롬 플래싱, 공장 초기화는 사용자의 명시적인 승인 없이 실행하지 않는다.
- 특히 글로벌 롬 오류 때문에 정상 부팅이 막힐 수 있으므로 단순 검증 목적으로 태블릿을 재부팅하지 않는다.
- 원래 요구사항 문서는 `SEROTONIN_IMAGE_SLIDER_SPEC.md`이지만 이후 대화에서 추가된 요구사항과 현재 구현이 더 최신이다. 기존 기능을 제거하거나 Phase 1 수준으로 되돌리지 않는다.

## 2. 현재 빌드 상태

- 앱 버전: `1.9.0`
- versionCode: `49`
- 디버그 APK: `app\build\outputs\apk\debug\app-debug.apk` (태블릿 검증용, 데이터 보존 설치 가능)
- **배포용 서명 APK**: `app\build\outputs\apk\release\app-release.apk` (지인 배포용)

### 배포용 서명 (2026-07-31 구축)

- 키스토어: `serotonin-release.jks` (PKCS12, RSA 4096, 유효기간 10950일)
- 별칭: `serotonin`
- 인증서 DN: `CN=Lee Eunho, OU=serotonin Image Slider, O=serotonin, L=Seoul, C=KR`
- SHA-256: `cf797f3ff0c1053b88e1832fe7a55663c5ed83c2d6382899969c6bc882c1cb2e`
- 비밀번호는 `keystore.properties`에 있다. `.gitignore`에 `*.jks`, `*.keystore`, `keystore.properties`를 추가했다.
- 릴리스는 난독화하지 않는다(`isMinifyEnabled = false`). 지인 배포용이라 Compose·Room 반사 관련 위험을 피한다.

```powershell
.\gradlew.bat assembleRelease
```

**키스토어와 비밀번호를 잃어버리면 기존 설치본을 업데이트할 수 없다.** 두 파일을 별도 안전한 곳에 백업해 둔다.

**주의: 릴리스 APK는 디버그와 서명이 다르다.** 태블릿에 이미 디버그 빌드가 설치돼 있으면 릴리스로 덮어쓸 수 없고, 제거 후 재설치해야 하므로 앱 설정이 사라진다. 태블릿 검증은 디버그 빌드로 하고, 릴리스는 새로 설치하는 지인에게만 전달한다. 태블릿을 릴리스로 옮기려면 먼저 설정 백업을 내보낸 뒤 진행한다.

`keystore.properties`는 반드시 **BOM 없는 UTF-8**로 저장해야 한다. BOM이 있으면 첫 키 이름이 깨져 서명이 조용히 빠지고 `app-release-unsigned.apk`가 나온다. 이 사고를 막기 위해 `app/build.gradle.kts`에 서명 설정을 읽지 못하면 빌드를 중단하는 검사를 넣어 두었다.
- 2026-07-31에 `testDebugUnitTest`와 `assembleDebug` 모두 성공했다.
- 위 APK를 태블릿에 `adb install -r`로 설치했으며 데이터와 설정은 유지됐다.
- 2026-07-31 최종 UI 보완: 슬라이드쇼 왼쪽에 매우 옅은 세로형 `음악`/`소리` 볼륨 바를 추가했다. 음악과 영상 음량은 각각 0~100%로 저장되고 즉시 적용되며, 영상 음량 0%에서는 배경음악을 불필요하게 멈추지 않는다. 태블릿에서 두 바의 실제 표시까지 확인했다.
- 2026-07-31 08:5x 재검증: 빌드는 전부 up-to-date로 `BUILD SUCCESSFUL`이며 미반영 소스 변경이 없다.
- 2026-07-31 08:5x에 재생 모드를 `FORCE_RUNNING` → `RULES`로 되돌렸다. 사진·음악 모두 운영 시간(07:00~22:00) 안이라 재생은 끊기지 않았다.

저장된 시간표(참고, 2026-07-31 기준):

- 사진 `07:00~22:00`, 휴식 없음
- 음악 `07:00~22:00`, 휴식 월요일 `08:00~16:00`

원격 웹 UI 없이 PC에서 모드를 바꿔야 할 때는 다음을 쓴다. 접속 코드는 서버 시작마다 무작위이고 홈 화면에만 표시되지만, `shared_prefs/wireless_upload.xml`의 `trusted_browser_token`은 영속이라 쿠키로 인증할 수 있다. PowerShell 5.1의 `Invoke-WebRequest`는 `Cookie` 헤더를 버리므로 원시 소켓을 써야 한다.

```powershell
# 서버 포트는 8080~8090, /proc/net/tcp6에서 확인
& $adb -s $s forward tcp:18080 tcp:8080
$token = (& $adb -s $s shell run-as com.serotonin.imageslider cat shared_prefs/wireless_upload.xml)
# X-Action: rules | start | stop | shutdown | restart
```

빌드 환경은 Windows/PowerShell이다. PC의 전역 `JAVA_HOME`이 잘못되어 있을 수 있으므로 다음처럼 현재 프로세스에서 지정한다.

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
$env:ANDROID_HOME='C:\Users\apath\AppData\Local\Android\Sdk'
.\gradlew.bat testDebugUnitTest assembleDebug
```

설치 예시:

```powershell
$adb='C:\Users\apath\AppData\Local\Android\Sdk\platform-tools\adb.exe'
& $adb devices -l
& $adb -s '<현재 연결된 serial>' install -r 'app\build\outputs\apk\debug\app-debug.apk'
```

무선 ADB 주소와 포트는 재연결 때 바뀐다. 마지막 확인 당시 장치는 Lenovo 계열 `TB361FU`로 표시됐고 IP는 `192.168.0.41`이었지만 이를 고정값으로 가정하지 않는다.

### USB ADB가 안 잡힐 때 (2026-07-31 해결)

증상: USB로 연결하면 파일 전송(MTP)은 잘 되고 장치 관리자에도 `ADB Interface`가 **오류 없이** 보이는데, `adb devices`에는 나타나지 않는다. 태블릿에서 USB 디버깅을 껐다 켜도 소용없다.

원인은 태블릿이 아니라 Windows다. 태블릿 쪽은 정상이다(`sys.usb.state=mtp,adb`, `adb_enabled=1`, `adbd` running).

- 태블릿은 Lenovo `VID_17EF`로 잡히는데, PC에 설치된 ADB 드라이버 INF들이 이 ID를 커버하지 않는다(`oem37.inf`=Samsung, `oem40.inf`=MediaTek).
- 매칭되는 INF가 없어 Windows가 **범용 WinUSB**를 붙인다(`@winusb.inf,%usb\ms_comp_winusb.devicedesc%`).
- 범용 WinUSB는 adb가 장치를 찾을 때 쓰는 인터페이스 GUID `{F72FE0D4-CBCB-407d-8814-9ED673D0DD6B}`를 등록하지 않는다.
- 그래서 장치는 멀쩡해 보이는데 adb만 못 본다.

해결: 해당 장치 인스턴스의 `Device Parameters`에 `DeviceInterfaceGUIDs`(REG_MULTI_SZ)로 위 GUID를 등록하고 케이블을 다시 꽂는다.

**주의: 이 키는 USB 포트별 · USB 모드별로 따로 생성된다.** 태블릿은 모드에 따라 PID가 달라진다.

| PID | 모드 |
|---|---|
| `7F4F` | 파일 전송(MTP) + ADB |
| `7F53` | 다른 전송 모드 + ADB |
| `2E46` | USB 테더링(RNDIS) + ADB |

즉 포트를 안 바꿔도 USB 모드를 바꾸면 다시 안 잡힌다.

자동화 스크립트를 만들어 두었다: `C:\Users\apath\Desktop\USB디버깅_고치기\USB디버깅 고치기.cmd` (더블클릭, 관리자 승격 자동)

- VID를 하드코딩하지 않고 **USB 인터페이스 클래스 `Class_ff&SubClass_42&Prot_01`**(Android ADB 인터페이스 표준 클래스)로 대상을 찾는다.
- MTP(`Class_06`)는 자동 제외되므로 파일 전송 기능은 건드리지 않는다.
- 다른 Android 기기에도 그대로 동작한다.

2026-07-31 기준 `VID_17EF&PID_7F4F&MI_01`에는 적용 완료했고 유선 ADB가 동작한다. 나머지 모드(`7F53`, `2E46`)는 미적용 상태이므로 해당 모드에서 안 잡히면 위 스크립트를 실행한다.

참고: 재부팅하면 무선 디버깅이 꺼진다. 유선이 되면 이 번거로움이 사라진다.

시도했으나 쓸 수 없었던 방법:

- Google USB Driver의 `android_winusb.inf`에 Lenovo ID 추가 → `.cat` 서명이 깨져 Windows 11이 설치를 거부한다. 드라이버 서명 강제를 끄는 것은 보안상 하지 않는다.
- Lenovo 공식 태블릿 드라이버 → 지원 페이지에 Windows용 ADB 드라이버가 확인되지 않는다.
- 제3자 드라이버 배포 사이트 → 서명 불명, 애드웨어 동반 위험으로 사용하지 않는다.

## 3. 기술 구조

- Kotlin
- Jetpack Compose + Material 3
- Navigation Compose
- Room: 폴더/미디어 인덱스
- Preferences DataStore: 앱 설정
- Media3 ExoPlayer/MediaSessionService: 음악 및 영상
- AlarmManager: 사진·음악 시작/종료, 휴식 경계
- Storage Access Framework: 여러 내부/외부 폴더
- CameraX + ML Kit: 사람 존재 감지
- EXIF: 촬영 일자와 사진 GPS
- 앱 내부 경량 HTTP 서버: Wi-Fi 업로드·원격 제어·원격 설정

주요 파일:

- `app/src/main/java/com/serotonin/imageslider/domain/model/Models.kt`: 핵심 모델과 `AppSettings`
- `app/src/main/java/com/serotonin/imageslider/data/datastore/SettingsRepositoryImpl.kt`: 설정 영속화
- `app/src/main/java/com/serotonin/imageslider/data/database/`: Room DB
- `app/src/main/java/com/serotonin/imageslider/ui/HomeScreen.kt`: 메인 수채화 UI
- `app/src/main/java/com/serotonin/imageslider/ui/SettingsScreen.kt`: 태블릿 설정 UI
- `app/src/main/java/com/serotonin/imageslider/ui/SlideshowScreen.kt`: 사진·영상·오버레이·달력·날씨
- `app/src/main/java/com/serotonin/imageslider/ui/PhotoTransitions.kt`: 전환 효과
- `app/src/main/java/com/serotonin/imageslider/service/MusicPlaybackService.kt`: 음악 서비스
- `app/src/main/java/com/serotonin/imageslider/upload/WirelessPhotoUploadServer.kt`: 웹 UI와 API
- `app/src/main/java/com/serotonin/imageslider/scheduler/PlaybackScheduler.kt`: 정확한 예약 알람
- `app/src/main/java/com/serotonin/imageslider/receiver/ScheduleReceiver.kt`: 예약 실행
- `app/src/main/java/com/serotonin/imageslider/control/PlaybackModeController.kt`: `RULES`, `FORCE_RUNNING`, `FORCE_STOPPED`
- `app/src/main/java/com/serotonin/imageslider/control/SlideshowLauncher.kt`: 잠금 화면/백그라운드 슬라이드쇼 시작
- `app/src/main/java/com/serotonin/imageslider/service/RemoteControlService.kt`: 원격 연결 유지용 foreground service

## 4. 현재 구현된 사용자 기능

### 슬라이드쇼와 영상

- 사진과 영상을 같은 재생목록에서 재생한다.
- 사진 순차/무작위, 이어보기/처음부터, 표시 시간, 전환 시간을 설정한다.
- 다수의 전환 효과와 설정 화면 미리보기가 있다.
- FIT_BLUR, FIT_BLACK, FILL_CROP 표시 모드가 있다.
- 몰입형 전체화면에서 Android 하단 아이콘과 상태 표시줄을 숨긴다.
- 하단 조작 버튼은 시스템 내비게이션과 겹치지 않게 처리돼 있다.
- 현재 순서/전체 개수 표시를 옵션으로 켜고 끈다.
- 즐겨찾기, 숨김, 숨긴 항목 복원이 있다.
- 영상이 재생될 때 다음 두 모드 중 하나를 선택한다.
  - 영상 소리 재생 + 배경음악 일시정지
  - 영상 무음 + 기존 배경음악 유지
- 재생 불가 영상은 진단 기록 후 다음 항목으로 넘어간다.

### 음악

- Media3 foreground service를 사용한다.
- 순차/무작위, 반복 방식, 이어보기, 앱 내부 음량, 페이드 인/아웃이 있다.
- 작은 반투명 미니 라디오에서 현재 곡과 음량을 조절한다.
- 슬라이드쇼 나가기와 전체 종료 시 음악을 정지한다.

### 사진 추억 정보·달력·날씨

- 사진 GPS가 있을 때만 촬영 위치를 표시한다. 현재 기기 위치를 사진 위치처럼 표시하면 안 된다.
- 사진과 영상의 촬영 날짜/시간을 표시한다.
- 촬영 날짜·위치 글자 크기를 조절한다.
- 투명 달력은 드래그로 위치를 바꾸고 크기를 조절한다.
- 달력은 일요일부터 시작하며 한국 휴일을 표시한다.
- 날씨 표시를 켜고 끌 수 있고 크기를 조절한다.
- 날씨는 1열에 오늘 시간대별 예보, 2열에 일주일 예보를 표시한다.
- GPS 실패 시 도시를 직접 입력할 수 있어야 한다.

### 사람 감지 화면 보호

- 전면 카메라로 사람의 존재 여부만 로컬 판정한다.
- 얼굴 영상/정보를 저장하거나 전송하지 않는다.
- 설정 시간 동안 사람이 없으면 검은 화면으로 전환하지만 슬라이드 재생 자체는 중지하지 않는다.
- 사람을 다시 감지하면 즉시 밝아진다.

### 예약과 원격 강제 모드

- 사진·영상과 음악의 운영 시간을 각각 설정한다.
- 사진과 음악의 요일별 휴식 시간을 각각 설정한다.
- 야간을 가로지르는 운영/휴식 시간도 지원한다.
- 원격에서 시간표와 무관하게 강제 시작할 수 있다.
- 원격에서 강제 종료할 수 있다.
- `설정한 시간표로 작동`을 누르면 `RULES` 모드로 돌아간다.
- `FORCE_RUNNING` 중에도 태블릿 슬라이드쇼의 나가기 버튼은 동작해야 한다.
- 전체 기능 종료 후에도 원격 연결은 남아 휴대폰에서 다시 시작할 수 있어야 한다.

### Wi-Fi 업로드·원격 웹 UI

- 태블릿에서 로컬 HTTP 서버를 시작하고 QR/접속 코드로 접속한다.
- 기본 사진 저장 위치는 DCIM이다.
- 모바일 파일 선택 버튼을 크게 표시한다.
- 여러 파일 및 폴더 단위 업로드를 지원한다.
- 앱 차원의 용량 제한을 두지 않고 파일별 진행률과 업로드 중지를 제공한다.
- 같은 내용의 중복 파일은 자체적으로 걸러낸다.
- 메인 웹 화면에서 보유 미디어 전체를 즉시 불러오지 않는다.
- `보유 사진·영상 보기` 또는 음악 보기를 눌러 별도 라이브러리 화면을 연다.
- 라이브러리에서 폴더 필터, 원본 보기/다운로드, 개별/선택/전체 삭제를 지원한다.
- 전체 삭제는 웹 UI 이중 확인 + 서버 헤더 `DELETE_ALL_CONFIRMED` 검증을 거친다.
- 웹 원격에서 슬라이드쇼 시작/종료/시간표 복귀/모든 기능 종료·재시작을 제공한다.
- 웹 `/settings`에서 대부분의 태블릿 옵션을 원격 설정한다.

주요 HTTP 경로:

- `/`: 업로드 및 원격 메인
- `/library?type=photo|music`: 라이브러리
- `/settings`: 원격 설정
- `/api/status`, `/api/settings`, `/api/library`, `/api/gallery`
- `/api/action`, `/api/delete`, `/api/delete-all`
- `/thumbnail`, `/media`, `/upload`

### 1.14.0 — 휴지통, 음악 목록, 시간대별 음량, 배터리 절약

**지우기는 반드시 되돌릴 수 있어야 한다.** 슬라이드쇼에서 바로 지우는 단추를 넣어 달라는 요청인데, 어르신이 잘못 눌러 가족 사진이 사라지면 안 된다. 그래서 `media/MediaTrash.kt` 를 먼저 만들고 그 위에 단추를 얹었다.

- **Android 에는 앱이 쓸 수 있는 공용 휴지통이 없다.** `MediaStore` 휴지통은 API 30+ 에서 확인 창을 띄워야 하고 SAF 파일에는 아예 못 쓴다. 사진은 두 경로 모두에서 오므로 **직접 옮겨 두는 것 말고는 방법이 없다**
- 순서는 **복사 → 확인 → 삭제**다. 복사에 실패하면 원본을 건드리지 않는다. 원본을 못 지우면 복사본을 지워 같은 사진이 두 장 남지 않게 한다
- **되돌리는 곳은 원래 폴더가 아니라 `DCIM/Serotonin Image Slider`**(음악은 `Music/…`)다. 원래 폴더는 SAF 권한이 그 사이 풀렸을 수 있어 확실하지 않은데, 이 폴더는 `MediaRepository` 가 이미 읽고 있어 되돌리는 즉시 재생목록에 나타난다. 화면에도 이 사실을 밝혀 둔다
- 보관 기간(기본 30일)이 지나면 앱 시작 때 `purgeExpired` 가 지운다. 사진은 용량이 커서 안 지우면 저장 공간을 먹는다
- 지우거나 되돌린 뒤에는 **`WirelessPhotoUploadServer.notifyMediaChanged()` 를 부른다.** 안 부르면 폴더 스캔 캐시에 남아 지운 사진이 계속 나온다

**음악 목록 창** — 미니 라디오의 목록 단추. 목록은 서비스가 아니라 `SlideshowViewModel.musicItems`(저장소 직접 구독)에서 온다. 서비스가 안 떠 있어도 목록이 보여야 하고, 서비스가 `setMediaItems` 에 쓰는 것과 같은 저장소라 번호도 맞는다. 지금 나오는 곡은 번호가 아니라 **제목으로** 찾는다. 무작위 재생 중에는 그쪽이 확실하다.

**긴 제목은 `basicMarquee` 로 흘린다.** `softWrap = false` 를 같이 줘야 한다.

**시간대별 음악 크기** — `core/util/VolumeSchedule.kt`. `HH:mm-HH:mm=NN` 을 `;` 로 이은 형식이라 요일별 휴식과 같은 모양이다. 겹치면 앞에 적은 것이 이기고, 밤을 가로지르는 구간도 된다.

- `MusicPlaybackService` 가 **1분마다 다시 판정**한다(`minuteTicks`). 안 그러면 22:00 이 되어도 이미 나오던 음악은 그대로다
- **손으로 조절하는 중(`LiveVolume`)에는 시간대 값을 끼워 넣지 않는다.** 끌어올린 소리가 곧바로 되돌아가면 고장 난 것처럼 보인다
- 페이드 목표도 저장된 값이 아니라 **시간대 값**을 쓴다. 안 그러면 밤에 조용히 시작한 음악이 페이드가 끝나는 순간 낮 음량으로 튄다

**배터리 절약 대기** — `core/util/BatteryGuard.kt`(판정) + `control/BatteryRest.kt`(실행). `RemoteControlService` 가 `ACTION_BATTERY_CHANGED` 를 받아 부른다.

- **멈추는 값(15%)과 되돌아오는 값(40%)을 다르게 둔 것이 핵심이다.** 같으면 그 언저리에서 켜졌다 꺼졌다를 반복한다. 사용자가 붙여 놓아도 `normalizeResume` 이 5%p 이상 벌린다
- **쉬는 동안에는 `preventDeepSleep` wake lock 을 놓는다.** 배터리가 바닥나는 판에 CPU 를 붙잡고 있으면 앞뒤가 맞지 않는다
- 되돌아올 때 무턱대고 재생하지 않고 **`BootRecoveryReceiver.schedule`** 로 시간표를 다시 판정한다. 밤중에 충전이 끝났다고 켜지면 안 된다. 부팅 복구와 같은 경로라 규칙이 갈라지지 않는다
- 알림만으로는 놓치기 쉬워 **홈 화면에도 빨간 카드**를 띄운다

실기기 검증(1.14.0, 릴리스 빌드): `dumpsys battery unplug` + `set level 10` 으로 위장하니 알림이 뜨고 wake lock 이 풀리며(`REL Serotonin:StayAwake`) 화면이 잠겼다. `dumpsys battery reset` 으로 되돌리니 알림이 사라지고 wake lock 이 다시 잡혔다(`ACQ`). 단위 테스트 87건.

**주의: `dumpsys battery set ac 1` 만으로는 방송이 안 오는 것 같다.** 위장 상태에서 되돌리는 검증은 `dumpsys battery reset` 을 쓴다.

### 1.13.x — 「몇 년 전 오늘」, 소리 막대, 전환 효과 정리

**「음악」 막대는 앱 안에서만 줄이는 값이다.** 100% 로 올려도 태블릿 자체 볼륨이 낮으면 작게 들린다. 사용자가 옆면 볼륨 버튼을 눌러 해결하고 있었다. `core/util/DeviceVolume.kt` 로 **태블릿 미디어 볼륨(`STREAM_MUSIC`)** 을 직접 조절하는 「소리」 막대를 넣었다. 사진·영상 어디서나 보인다.

- **막대는 둘만 둔다 — 소리(태블릿 전체) / 음악(앱 음악).** 1.13.1 에서 영상 막대까지 셋을 두었더니 어느 것을 만져야 할지 헷갈린다는 지적이 나와 1.13.2 에서 뺐다. 영상 소리는 화면 위 「영상 소리 듣기」 버튼으로 켜고 크기는 설정에서 정한다. **다시 늘리지 말 것**
- `setStreamVolume` 에 `FLAG_SHOW_UI` 를 주지 않는다. 슬라이드쇼 위에 시스템 볼륨 창이 뜨면 사진을 가린다
- 옆면 버튼으로 바뀐 값도 따라오도록 2초마다 다시 읽는다
- 실기기 검증: 막대를 위로 끌면 `streamVolume` 12 → 14, 아래로 끌면 0 으로 바뀌는 것을 확인했다

**「화려한 랜덤」이 모든 효과에서 고르게 했다.** 예전에는 화려한 여섯 가지에서만 골랐다.

**주의: 고른 값을 `photoContentTransform` 과 `revealStyleOf` **양쪽에 같이** 넘겨야 한다.** 조각·모자이크 연출은 덮개를 따로 그리는데, 두 곳이 서로 다른 효과를 고르면 덮개가 안 걷힌다. 그래서 `SlideshowScreen` 에서 `remember(transitionType, current?.uri)` 로 사진마다 한 번만 고르고 두 곳에 같은 값을 넘긴다. `photoContentTransform` 안에서 매번 새로 고르면 화면을 다시 그릴 때마다 효과가 바뀐다.

`크로스 페이드` 를 뺐다(13종 → 12종). `when` 분기가 없던 항목이라 목록에서만 지웠다. 예전 설정에 남아 있어도 기본 페이드로 떨어져 보이는 것은 같다.

**「몇 년 전 오늘」** — `core/util/YearsAgoToday.kt`. 오늘과 월·일이 같은 사진에 `3년 전 오늘` 을 촬영 날짜 옆에 붙인다. 올해 사진(0년)은 제외하고, 2월 29일 사진은 평년에 28일로 억지로 맞추지 않는다.

「더 자주 보이기」는 재생목록 10장마다 그날 사진을 한 장씩 **추가로** 끼워 넣는다. 촬영 날짜는 EXIF 를 읽어야 알 수 있어 비용이 크므로, **평소 재생목록으로 먼저 시작하고 다 찾은 뒤에 목록을 바꾼다.** 결과는 `PhotoLocationResolver` 가 캐시한다.

## 밤마다 꺼지던 원인 — OTA 자동 업데이트 (2026-08-03 확정)

**공장 초기화가 OTA 를 되살린 것이 원인이었다.** 초기화 전에는 꺼 두었는데 08-01 초기화로 공장 기본값(켜짐)으로 돌아갔고, 그때부터 매일 밤 사고가 났다.

2026-08-03 아침, 화면에 **"업데이트를 완료하기 위해 시스템이 다시 시작됩니다"** 가 떴다. 재시작하자 **눈앞에서 커널 패닉이 났고 롬 버전은 그대로였다.** 설치에 실패한 것이다. 실패했으니 다음 밤에 또 시도한다.

```
kernel_panic  08-03 08:08:33   ← 업데이트 재시작 (직접 목격)
kernel_panic  08-03 07:42:45
kernel_panic  08-02 07:56:33
롬: ZUI_17.0.10.231 변화 없음
```

Android 는 업데이트를 **밤중에** 설치한다. "밤에만 죽는다"가 이걸로 설명된다.

**조치 (초기화 전 상태로 복구):**

```
pm disable-user --user 0 com.lenovo.ota
settings put global auto_update_system 0
settings put global ota_disable_automatic_update 1
```

**이 태블릿에서 OTA 를 다시 켜지 말 것.** 하드웨어(TB365FC)와 다른 ROW 롬을 업데이트하면 지금보다 나빠진다. **공장 초기화를 하면 반드시 이 세 가지를 다시 꺼야 한다.**

### 2026-08-04 — OTA 도 원인이 아니었다

**OTA 를 끈 채로 밤을 보냈는데 네 번째 패닉이 났다.**

```
kernel_panic  1785796286 → 2026-08-04 07:31:26   ← OTA 꺼진 상태
kernel_panic  1785712113 → 2026-08-03 08:08:33
kernel_panic  1785710565 → 2026-08-03 07:42:45
kernel_panic  1785624993 → 2026-08-02 07:56:33

com.lenovo.ota 꺼짐 유지 · auto_update_system=0 유지
```

08-03 아침의 업데이트 재시작이 패닉을 낸 것은 사실이지만, **밤마다 죽는 것과는 별개였다.** OTA 는 계속 꺼 두되 원인 목록에서는 뺀다.

**부팅이 대체로 4번 만에 성공한다.** 사용자가 확인한 일정한 패턴이다. 무작위가 아니라는 뜻이라 단서가 될 수 있다. 냉간 부팅 직후에는 검사가 실패하고 몇 번 전원을 넣어 따뜻해지면 통과하는 식일 수 있으나 확정하지 못했다.

**없는 센서를 롬이 읽고 있다.** 하드웨어 불일치의 직접 증거다.

```
Temperature{mValue=125.0, mType=5, mName=POWER_AMPLIFIER, mStatus=6}
```

`mStatus=6` 은 종료(SHUTDOWN) 등급이고 `125.0` 은 센서 읽기 실패 시 나오는 값이다. **이 태블릿은 Wi-Fi 전용이라 셀룰러 전력 증폭기가 없다.** 전체 열등급은 `0` 이라 이것 때문에 지금 꺼지는 것은 아니지만, 롬이 이 하드웨어를 잘못 알고 있다는 증거다. CPU 온도도 슬라이드쇼만 도는데 59~73°C 로 높다.

**1.13.4 에서 심장박동 기록을 넣었다.** `diagnostics/HeartbeatLog.kt` 가 `RemoteControlService` 에서 5분마다 시각·배터리·온도·열등급·화면 상태를 파일에 적는다. **기록이 끊긴 마지막 줄이 사망 시각이다.** 네 번 모두 아침에 발견만 했을 뿐 언제 죽었는지 몰라 원인을 좁힐 수 없었다.

```
adb shell cat /sdcard/Android/data/com.serotonin.imageslider/files/diagnostics/heartbeat.log
```

죽기 전 온도가 오르면 발열, 평온하다 끊기면 발열이 아니다. 새벽 특정 시각에 몰리면 그 시각에 도는 작업을 찾는다.

### 가장 유력한 후보 — `com.lenovo.tbengine` (UDSEngine), 새벽 2시

**사용자가 08-04 새벽 1시까지 정상 작동을 확인했다.** 사망 구간이 `01:00~07:31` 로 좁혀졌고, 그 구간에 예정된 알람이 **딱 하나뿐**이었다.

```
2026-08-05 02:00:20  com.lenovo.tbengine  TBENGINE_ALARM  (RTC_WAKEUP, window=0, 2개)
```

`RTC_WAKEUP` 이라 잠들어 있어도 깨워서 실행한다. 정체는 **UDSEngine** 이다.

```
codePath = /system/priv-app/UDSEngine
flags    = [ SYSTEM HAS_CODE PERSISTENT ]
권한     = SHUTDOWN · RECOVERY · INSTALL_PACKAGES · MANAGE_EXTERNAL_STORAGE
```

**`com.lenovo.ota` 와 다른 컴포넌트다.** OTA 를 껐는데도 죽은 이유가 이걸로 설명된다. 기기를 끄고 복구 모드로 들어가고 패키지를 설치할 수 있는 서비스가, 맞지 않는 롬 위에서 매일 새벽 2시에 무언가를 시도하는 셈이다.

**08-04 에 껐다.**

```
pm disable-user --user 0 com.lenovo.tbengine
am force-stop com.lenovo.tbengine
```

끈 뒤 `TBENGINE_ALARM` 이 사라졌고, **사망 구간에 예정된 알람이 하나도 남지 않았다.** 되돌리려면 `pm enable com.lenovo.tbengine`.

**확정됐다 (2026-08-06).** `heartbeat.log` 가 직접 증거를 줬다. 예전에 `TBENGINE_ALARM` 이 돌던 02:00 을 **이틀 연속 끊김 없이 지났다.**

```
[08-05 01:51:10] 배터리 60% 24.7°C 충전중 · 열등급 0 · 화면 꺼짐
[08-05 02:01:10] 배터리 60% 24.7°C 충전중 · 열등급 0 · 화면 꺼짐   ← 무사 통과
[08-06 01:51:33] 배터리 23% 28.7°C 배터리 · 열등급 0 · 화면 꺼짐
[08-06 02:01:33] 배터리 23% 28.7°C 배터리 · 열등급 0 · 화면 꺼짐   ← 무사 통과
```

08-04 07:40 부터 08-06 09:26 까지 5분 기록이 **한 번도 끊기지 않았다.** 매일 밤 죽던 것이 끈 다음 날부터 딱 멈췄다.

**끄는 것만으로는 부족해서 결국 사용자 0 에서 제거했다 (2026-08-06).**

`pm disable-user` 로 꺼 두었더니 재부팅 뒤 **「UDS 실시간 엔진이(가) 중지됨」 시스템 창**이 화면을 덮었다. 이 패키지는 `PERSISTENT` 플래그라 Android 가 계속 띄우려다 실패하기 때문이다. 무인으로 켜 두는 액자에 이 창이 뜨면 사진을 가린다.

```
pm uninstall -k --user 0 com.lenovo.tbengine     # 사용자 승인 후 실행함
```

root 없이 되고 **시스템 파티션의 원본은 그대로 남는다.** 되돌리려면 `pm install-existing com.lenovo.tbengine`.

**공장 초기화하면 반드시 다시 해야 한다.** `com.lenovo.ota` 와 함께 목록에 넣어 둘 것.

### 08-06 아침에 꺼진 것은 커널 패닉이 아니라 배터리 방전이었다

같은 `heartbeat.log` 가 이것도 밝혀 줬다. 08-05 10:31 에 충전이 멈춘 뒤 **23시간 동안 배터리로만 돌다가** 08-06 09:26 에 2% 로 끊겼다.

```
[08-05 10:31:19] 배터리 59% … 배터리     ← 여기서 충전이 끊겼다
[08-06 07:31:39] 배터리 15% … 배터리
[08-06 09:26:39] 배터리  2% … 배터리     ← 마지막 줄, 방전으로 사망
[08-06 12:22:27] 배터리 60% … 충전중     ← 사용자가 다시 꽂음
```

`persist.sys.boot.reason.history` 의 `kernel_panic` 세 줄(12:21:47 · 12:23:23 · 12:28:07)은 **방전 후 다시 켤 때 난 것**이다. 「4번 만에 부팅 성공」이 바로 이 구간이다. 밤사이 사망과는 무관하다.

**진짜 원인은 충전이 부족한 것이다.**

```
Max charging current: 500000      ← 500mA. USB 2.0 저전력 수준이다
battery_maintenance_on=1          ← 레노버 배터리 보호(60% 에서 충전 중단)
status: 4 (NOT_CHARGING)          ← 꽂혀 있는데도 충전하지 않는다
```

슬라이드쇼를 돌리는 소비 전류가 500mA 를 넘으므로 **꽂아 두어도 순 소모가 된다.** 배터리 보호가 60% 에서 충전을 끊으면 그 뒤로는 계속 줄기만 한다. 해결은 소프트웨어가 아니라 **2A 이상 제대로 된 충전기와 케이블**이다. 사용자에게 이 점을 알렸다.

1.14.0 의 **배터리 절약 대기**가 이 사고의 완충 장치다. 15% 에서 멈추고 화면을 끈 채 충전을 요청하므로 0% 까지 가지 않는다. 다만 근본 해결은 아니다.

### 여기까지 오며 기각한 가설들 (다시 파지 말 것)

- **A/B 슬롯 불일치** — B 슬롯을 A 와 맞춰도 다음 날 재발 (6-1절)
- **OTA 자동 업데이트** — 껐는데도 08-04 에 네 번째 패닉. 업데이트 재시작이 패닉을 낸 것은 사실이나 밤마다 죽는 것과는 별개였다
- **깊은 절전 전환** — 낮에 2시간 강제 절전해도 무사고, 절전 방지를 켠 밤에도 사망. 양쪽 모두 음성이었다
- **Lenovo 하드웨어 검사를 끄기** — 검사는 원인이 아니라 결과 보고다. 부트로더 단계라 앱이 닿지 못하고 부트로더는 잠겨 있다

### 1.12.0 — 커널 패닉 확인, 「태블릿을 재우지 않기」

**밤사이 꺼지는 원인이 커널 패닉으로 확인됐다.** 2026-08-02 아침에 세 번째로 발생했고, 부팅 이력이 증거다.

```
persist.sys.boot.reason.history
  kernel_panic,init,1785624993   → 2026-08-02 07:56:33
  kernel_panic,init,1785567809   → 2026-08-01 16:03:29
  reboot,factory_reset,...
```

`bootreason` 은 **직전 종료가 왜 일어났는지**를 담는다. 앱 기록(`music.log`)이 `01:41` 까지 살아 있었고 그 뒤 종료 기록은 이 하나뿐이므로, 밤사이 시스템이 무너진 것이다.

**따라서 아침의 "The current system is not compatible with the hardware" 화면은 원인이 아니라 결과 보고다.** 무너진 뒤 다시 켤 때 검사가 불일치를 알려 주는 것뿐이다. **이 검사를 끄자는 요청이 나오면 거절할 것** — 끈다고 패닉이 없어지지 않고, 아무 설명 없이 죽는 태블릿이 될 뿐이다. 게다가 검사는 부트로더 단계라 앱이 닿을 수 없고 부트로더는 잠겨 있다(`flash.locked=1`).

**패닉 지점은 확정하지 못했다.** `/sys/fs/pstore` 가 root 권한을 요구해 읽지 못한다.

**완화책으로 `preventDeepSleep`(기본 켬) 을 넣었다.** `RemoteControlService` 가 `PARTIAL_WAKE_LOCK`(`Serotonin:StayAwake`)을 **앱이 사는 동안 계속** 잡는다. 일정 지점마다 붙였다 떼지 않으므로 빠질 구멍이 없다.

- CPU 만 깨어 있고 **화면은 꺼지며 소리도 나지 않는다**. `screenOffOnBreak` 의 `lockNow()` 와 충돌하지 않는다
- 주기적으로 깨우는 동작을 **일부러 넣지 않았다**. 운영 시간 밖에는 슬라이드쇼·음악이 이미 멈춰 있어 대기 중인 원격 서버만 남는다
- MediaTek 계열에서 패닉이 절전 전환 순간에 나는 경우가 흔해 그 경로를 없애 보는 것이다. **근거는 정황뿐이고 해결이 아니라 시도다**

실기기 전 구간 검증(1.12.0): 시작 `08:22` / 휴식 시작 `08:24` / 휴식 종료 `08:25` / 종료 `08:27` — 네 지점 모두에서 wake lock 유지, 휴식·종료 시 화면은 같은 주기 안에 `Awake → Dozing` 전환.

**1.12.1 에서 구멍 하나를 막았다.** wake lock 을 `RemoteControlService` 가 들고 있는데, 홈 화면의 **「서버 중지」** 가 `stopService` 로 이 서비스를 함께 내려 **절전 방지가 조용히 풀렸다.** 실제로 그 상태로 발견됐다.

- `WirelessPhotoUploadServer.stop()` 은 이제 서비스를 죽이지 않고 `ACTION_SERVER_STOPPED` 만 보낸다. 계속 살지는 서비스가 `preventDeepSleep` 을 보고 정한다
- `MainActivity` 가 설정을 구독하다가 `preventDeepSleep` 이 켜져 있으면 서비스를 확실히 띄운다. 무선 서버를 안 쓰는 사람도 절전 방지가 걸리게 하려는 것이다
- 검증: 서버가 꺼진 상태에서도 `PARTIAL_WAKE_LOCK 'Serotonin:StayAwake'` 유지 확인

**앞으로 wake lock 을 다른 서비스로 옮기지 말 것.** 어떤 서비스든 `stopService` 되는 경로가 있으면 같은 구멍이 다시 생긴다. 옮긴다면 그 서비스가 죽는 모든 경로를 먼저 확인한다.

**판정 방법:** 다음 날 아침 `getprop persist.sys.boot.reason.history` 에 새 `kernel_panic` 이 늘었는지 본다. 늘지 않으면 효과가 있는 것이고, 늘면 절전이 원인이 아니므로 **PRC 롬 복원 외에 남은 수가 없다**(6-2절).

### 1.11.5 — 예약 시각에 음악만 안 나오던 문제

**증상.** 시작 시각에 사진은 나오는데 음악만 안 났다. 수동 재생은 됐고, 휴식 시작 시 정지도 됐다. 휴식이 끝나도 음악만 복귀하지 못했다.

**진단 수단부터 만들어야 했다.** 이 태블릿(ZUI 릴리스 빌드)은 **앱의 `Log.i` 를 logcat 으로 전혀 내보내지 않는다.** 확실히 실행된 코드의 로그조차 안 나온다. 그래서 `diagnostics/MusicDiagnostics.kt` 로 파일에 남겼다. 위치를 `getExternalFilesDir` 로 잡은 것은 릴리스 빌드에서 `run-as` 가 막혀 내부 저장소를 못 읽기 때문이다.

```
adb shell cat /sdcard/Android/data/com.serotonin.imageslider/files/diagnostics/music.log
```

**기록이 원인을 그대로 보여 줬다.**

```
[01:23] 예약 MUSIC_START → 재생
[01:23] 명령 PLAY · 현재 0곡
[01:23] 재생목록 2곡 읽음
[01:23] 명령 STOP · 현재 2곡 · 재생중=true   ← 끼어든 정지
[01:23:01] 명령 PLAY · 현재 2곡 · 재생중=true
```

원인은 두 개가 겹친 것이었다.

1. **`SlideshowScreen` 이 설정을 읽기 전에 음악 시간표를 판정했다.** 저장된 설정이 도착하기 전에는 기본값(음악 `07:00~22:00`)이 들어 있다. 새벽에 슬라이드쇼가 열리면 "지금은 음악 시간이 아님"으로 보고 예약이 막 시작시킨 음악에 정지 명령을 던졌다. `state.isLoading` 동안에는 판정하지 않도록 했다.
2. **정지는 음량을 0 으로 줄여 놓는데 `ACTION_PLAY` 가 그냥 `play()` 만 불렀다.** 그래서 다시 재생해도 소리가 나지 않았다. `resumeWithVolume()` 로 음량을 되돌린다.

**주의: 이 판정은 한 번만 하면 안 된다.** 예전에는 `LaunchedEffect` 가 한 번 판정하고 끝나서, 시작 시각 직전에 열리면 영원히 정지 상태였다. 지금은 20초마다 다시 보고 값이 바뀔 때만 명령을 보낸다.

**같이 고친 것.** 무선 서버가 `SocketTimeoutException` 으로 **앱 전체를 죽이고 있었다.** 브라우저가 연결만 열고 아무것도 안 보내면 발생한다. `handleClient` 를 `try/catch` 로 감쌌다. 앱이 죽으면 음악·예약이 함께 멈추므로 이것도 같은 증상으로 보였을 수 있다.

`startForeground` 실패도 잡아서 기록한다. 예전에는 조용히 죽었다.

실기기 검증(1.11.5): 시작 `01:32` 재생 ✓ / 휴식 `01:34` 정지 ✓ / 휴식 종료 `01:35` 재개 ✓ / 종료 `01:38` 정지 ✓

### 1.11.x — 권한 안내 자동화, 휴식 복귀, 화면 즉시 끄기

**Android 가 백그라운드 화면 실행을 막는 것이 "예약이 안 먹는다"의 진짜 원인이었다.** 공장 초기화로 권한이 전부 날아갔는데 앱이 아무 말도 하지 않아 증상으로만 나타났다. 로그로 확정했다.

```
E/ActivityTaskManager: Background activity launch blocked!
  callingPackage: com.serotonin.imageslider   result code=102 (ABORTED)
```

**첫 실행 권한 안내 화면을 만들었다.** `ui/PermissionSetupScreen.kt` + `core/util/RequiredPermissions.kt`. 빠진 권한이 있으면 앱 시작 시 자동으로 뜬다. 항목마다 「지금 허용하기」 버튼이 해당 Android 화면을 바로 연다. 돌아오면 `ON_RESUME` 으로 자동 재검사한다. **판정은 `RequiredPermissions` 한 곳에서만 한다** — 안내 화면·홈 경고·설정 탭이 어긋나지 않게 하려는 것이다.

필수 5개(다른 앱 위에 표시 / 전체 화면 알림 / 알람 및 리마인더 / 배터리 최적화 제외 / 화면 즉시 끄기)와 선택 2개(카메라·위치)를 나눠 보여 준다. 진행률은 필수만 센다. 건너뛰어도 **홈 화면에 빨간 경고 카드**가 남는다.

**`appops` 의 `default` 를 "거부"로 읽으면 안 된다.** `USE_FULL_SCREEN_INTENT` 는 `default` 여도 매니페스트 권한이 있으면 작동한다. 이걸 거부로 잘못 읽어 사용자에게 헛수고를 시켰다. 판정은 반드시 `canUseFullScreenIntent()` 같은 API 로 한다.

**휴식이 끝나면 복귀하지 못하던 문제.** 휴식 시작 때 `ACTION_STOP_SLIDESHOW` 가 `MainActivity.finish()` 로 앱을 통째로 닫아, 휴식이 끝날 때 없는 것을 새로 띄워야 해서 BAL 에 걸렸다. 방송에 `EXTRA_CLOSE_APP` 를 붙여 **「모든 기능 종료」만 앱을 닫고** 시간표 정지는 홈 화면으로만 돌아가게 했다.

**화면이 안 꺼지던 부작용.** 위 수정으로 앱이 살아남자 슬라이드쇼용 화면 유지가 풀리지 않았다. 두 곳이었다.

- `MainActivity` 가 `FLAG_KEEP_SCREEN_ON` 을 걸기만 하고 푸는 곳이 없었다
- `SlideshowScreen` 의 밝기 `DisposableEffect` 가 `onDispose` 에서 `keepScreenOn = true` 로 되어 있었다(오타). 앱이 닫히던 시절에는 드러나지 않았다

**화면 즉시 끄기.** `core/util/ScreenOff.kt` + `admin/ScreenLockAdminReceiver.kt`. 일반 앱이 화면을 곧바로 끄는 방법은 기기 관리자 `lockNow()` 뿐이다(`goToSleep` 은 시스템 앱 전용). **요구 권한은 `force-lock` 하나뿐**이며 초기화·비밀번호 권한은 요청하지 않는다. 설정 `screenOffOnBreak`(기본 켬)로 끄고 켠다. 허용하지 않아도 앱은 정상 동작하고 화면만 태블릿 자체 시간(기본 30초) 뒤에 꺼진다.

실기기 검증: 종료 시각 `23:58` 에 `running=True/Awake` → `running=False/Dozing` 으로 **같은 순간** 전환됨을 확인했다.

### 1.10.1 — 시간 휠 버그, 끝없이 도는 휠, 전환 효과 10종 정리

**분을 돌리면 시가 원래 값으로 되돌아가던 버그를 고쳤다.** `ui/WheelTimePicker.kt`.

원인은 `LaunchedEffect(listState)` 다. 키가 `listState` 라서 **한 번 시작하면 다시 시작하지 않는데**, 그 안의 collector 가 `onSelected` 람다를 통째로 붙잡고 있었다. 분 휠이 붙잡은 람다는 `onChange("%02d:%02d".format(hour, it))` 이고 여기의 `hour` 는 **첫 합성 당시의 시각**이다. 그래서 시를 09 → 11 로 바꾼 뒤 분을 돌리면 분 휠이 옛 시각인 09 로 문자열을 다시 만들어 내면서 시가 되돌아갔다.

`rememberUpdatedState` 로 `onSelected` 와 `selected` 를 감싸 해결했다. **키가 바뀌지 않는 `LaunchedEffect` 안에서 바깥 값을 읽을 때는 항상 이 처리가 필요하다.**

**휠이 끝없이 돌게 했다.** 23시·59분에서 더 내리면 목록 끝에 닿아 설정 화면이 대신 스크롤돼 버렸고, 0 으로 가려면 반대로 한참 되돌려야 했다. 실제 항목을 `LOOP_COUNT`(1000)바퀴 늘어놓고 가운데에서 시작한다. `LazyColumn` 은 보이는 서너 칸만 만들므로 6만 개라도 부담이 없다. 끝에 닿지 않으니 부모 스크롤로 새는 일도 사라진다.

이동 거리 계산은 `wheelStep(현재index, 목표, 개수)` 로 빼내 단위 테스트 7건을 붙였다. 59분→0분은 뒤로 59칸이 아니라 앞으로 1칸이다.

**전환 효과를 23종 → 13종으로 줄였다.** 뺀 10종은 `SLIDE_RIGHT`, `SLIDE_UP`, `SLIDE_DOWN`, `ZOOM_OUT`, `LIGHT_BURST`, `FIREWORK_ZOOM`, `SKY_DIVE`, `CROSS_FLIGHT`, `WAVE_ZOOM`, `POP_STAGE` 다. 모자이크·조각 계열 5종은 요청대로 그대로 두었다.

**주의: 뺀 10종 중 5종은 `when` 분기를 지우지 않았다.** `FIREWORK_ZOOM`, `SKY_DIVE`, `CROSS_FLIGHT`, `WAVE_ZOOM`, `POP_STAGE` 는 「화려한 랜덤」이 골라 쓰는 여섯 중 다섯이라 죽은 코드가 아니다. 목록에는 대표로 `TUNNEL` 만 남겼다. 분기를 지우면 「화려한 랜덤」이 전부 기본 페이드로 떨어진다. 나머지 5종(`SLIDE_RIGHT`·`SLIDE_UP`·`SLIDE_DOWN`·`ZOOM_OUT`·`LIGHT_BURST`)은 쓰는 곳이 없어져 분기까지 지웠다.

`SLIDE_LEFT` 는 하나만 남았으므로 이름을 `왼쪽 슬라이드` → `슬라이드` 로 바꿨다.

### 1.10.0 — 「생일 전에만 보이기」, 예고 30일, 음악 시간표 복사

**생일 예고 기간을 3일 → 30일로 바꿨다.** `FamilyAges.BIRTHDAY_NOTICE_DAYS`. 선물이나 잔치를 미리 준비하려면 3일은 짧다는 요청이다. 기존 `생일 미리 알림`도 함께 30일이 됐다.

**「생일 전에만 보이기」(`FamilyMember.beforeBirthdayOnly`) 를 추가했다.** 켜면 그 사람은 평소 사진 위에 나오지 않다가 생일 30일 전부터 당일까지만 나온다.

이때 표시하는 나이가 다른 사람과 다르다. 다른 사람은 **사진 찍은 날의 나이**인데 이 사람은 **생일이 드는 해의 나이**다. 헷갈리면 안 되므로 `올해 47살`처럼 연도를 밝힌다. 연말이라 다음 해 생일이 잡히면 `2027년 12살`로 적는다. 문구 앞머리도 🎂/🎈 가 아니라 🎁 을 쓰고 글자색도 다르게(하늘색) 했다.

음력 생일이면 `nextBirthday` 가 그 해 양력 날짜로 바꿔 주므로 `이모(음력) 생일 5월 10일` 처럼 실제 준비할 날짜가 나온다.

**저장 형식.** 네 번째 칸을 "표식 모음"으로 바꿨다. `L`=음력, `B`=생일 전에만, 둘 다면 `LB`. 예전 데이터의 `L` 한 글자도 그대로 음력으로 읽힌다. **`decode` 는 `flags.contains('L')` 로 판정하므로** 예전처럼 `== "L"` 비교로 되돌리면 `LB` 가 깨진다.

문구 중복을 막으려고 `describeAges`·`birthdayNotices`·`birthdayNames` 셋 다 이 사람을 걸러 낸다. 두 옵션을 같이 켜도 `birthdayCountdowns` 하나만 나온다.

**음악 운영 시간을 사진·영상과 똑같이 맞추는 버튼을 넣었다.** 시작·종료 시각과 **요일별 휴식까지** 한 번에 복사한다. 태블릿은 이미 같으면 버튼이 비활성화되고, 웹은 화면 값만 바꾸므로 `[태블릿에 옵션 저장]` 을 눌러야 실제로 저장된다.

세 가지 모두 웹 리모컨에 같이 넣었다(위 상시 규칙). 실기기 검증: 새 표식 `LB`/`B`/`L` 왕복, 예전 `L` 호환, 웹에서 버튼 클릭 시 시간·휴식 복사, 모바일 375px 폭에서 줄바꿈까지 확인했다. 테스트 53건.

### 1.9.2 — 업로드 중 이탈 방지, 웹에서 가족 생일 편집

**업로드가 끊기던 원인.** 메인 웹 화면의 관리 버튼 세 개 중 `프로그램 옵션 설정` 만 `target="_blank"` 가 빠져 있었다. 라이브러리 두 개는 새 창으로 열리는데 이것만 현재 페이지를 갈아치워서, 진행 중이던 `XMLHttpRequest` 가 통째로 죽었다. 새 창으로 바꿨다.

덤으로 `beforeunload` 를 걸어 업로드 중 뒤로 가기·창 닫기에도 한 번 물어보게 했다. 새 창 처리로 막을 수 없는 경로라서다.

**웹에서 가족 생년월일을 추가·삭제할 수 있게 했다.** 예전에는 등록 상태만 보여 주고 태블릿에서만 고칠 수 있었다. 이름·생년월일·음력·생일 알림을 줄 단위로 편집한다.

가족 줄에는 **`name` 속성을 붙이지 않았다.** 저장 코드가 `document.querySelectorAll('[name]')` 로 설정을 한꺼번에 훑기 때문에, 붙이면 엉뚱한 설정 키로 들어간다. 휴식 시간 편집기와 같은 방식으로 `saveFamily()` 결과를 따로 넣는다.

문자열 형식은 `이름|yyyy-MM-dd|알림|L` 을 `;` 로 이은 것으로 앱의 `FamilyAges.encode` 와 같다. 이름 값은 HTML 문자열이 아니라 DOM 속성으로 넣는다. `<`·`&` 가 든 이름에서 깨지기 때문이다.

**서버에서도 되걸러 낸다.** `saveRemoteSettings` 에서 `FamilyAges.decode` → `sanitizeName` → `encode` 를 태운다. 주의: **`decode` 는 이름 길이를 줄이지 않는다.** 자르는 것은 `sanitizeName` 이라 따로 걸어야 한다. 처음에 이걸 빠뜨려 15자 이름이 그대로 저장됐다.

실기기 검증(1.9.2, 릴리스 빌드): 잘못된 날짜·빈 이름 제거, 13명 → 12명, 15자 → 12자, 음력·알림 왕복 모두 확인했다.

### 1.9.1 — 설정 백업 코덱 분리

백업 인코딩을 `backup/SettingsBackupCodec.kt` 로 떼어내고 테스트 4건을 붙였다. 웹 리모컨에서 설정 JSON 을 내려받고 복원할 수 있다(`/api/settings` GET·POST).

**새 설정을 추가하면 `encode` 와 `decode` 양쪽에 반드시 함께 넣는다.** 빠뜨리면 백업 파일에 담기지 않아 복원할 때 조용히 사라진다. 파일 안에 같은 취지의 주석을 달아 두었다.

### 1.9.0 — 전환 효과 정리

밋밋한 효과 **19종을 제거**했다(`숨쉬기`, `아래로 밀어내기`, `모서리` 4종, `살짝` 2종 등 1.5.1 에서 한꺼번에 넣었던 것들). 42종 → **23종**이 됐다.

`빛으로 사라지기`(`GLOW_OUT`)는 남겼다. 같은 묶음이지만 **현재 태블릿이 쓰는 효과이자 앱 기본값**이라 지우면 저장된 설정이 무효가 된다.

효과를 지울 때는 `photoTransitionOptions` 목록과 `photoContentTransform` 의 `when` 분기를 **함께** 지운다. 목록에서만 지우면 죽은 코드가 남고, 분기에서만 지우면 고를 수는 있는데 아무 효과가 없다.

**기본값(`AppSettings.transitionType`)에 있는 효과는 지우지 않는다.** 지워야 한다면 기본값과 `AppSettingsTest` 를 먼저 바꾼다.

### 1.8.0 — 조각 전환 효과와 웹 설정 재구성

**조각 연출을 추가했다.** `ui/PhotoRevealOverlay.kt`. `AnimatedContent` 는 페이드·확대·이동만 되므로 "사진이 점점이 모여 맺히는" 연출을 만들 수 없었다.

**사진을 여러 번 그리지 않는다.** 사진은 평소대로 한 번만 그리고, 그 위에 검은 조각 덮개를 얹었다가 시간차로 지운다. 큰 사진에서도 부담이 없다. 14×9 격자에 조각마다 시작 시점을 다르게 준다.

추가한 효과: `모자이크 모임`(무작위), `물결 모자이크`(좌→우), `가운데서 퍼짐`, `점점이 모임`(원), `블라인드`(위→아래).

이 효과들은 `photoContentTransform` 에서 아주 짧은 겹침만 주고 실제 연출은 `PhotoSlide` 안의 덮개가 담당한다. 새 조각 효과를 추가하려면 `revealStyles` 지도와 `RevealStyle` 에 함께 넣는다.

**즐겨찾기 잔재 제거.** 웹 리모컨 버튼, 갤러리 별표 표시까지 없앴다.

**영상 소리 조절이 먹지 않던 문제.** 「소리」 막대는 영상 재생 중에만 의미가 있는데 사진에서도 늘 보였고, 기본값이 영상 무음이라 움직여도 아무 일이 없었다. 이제 **영상일 때만 표시**하고, 소리를 올리면 그 영상의 소리를 함께 켠다.

**웹 설정 페이지를 태블릿과 같은 7개 탭으로 다시 짰다.** 가족 나이·생일(읽기 전용), 요일별 휴식, 운영 상태 진단을 추가하고 제거된 항목(즐겨찾기, 표시 문구)을 뺐다.

**전환 효과 목록은 서버가 앱의 `photoTransitionOptions` 를 JSON 으로 내보낸다.** 앱에 효과를 추가해도 웹을 따로 고칠 필요가 없다. 예전에는 웹 HTML 에 17종이 하드코딩돼 있어 앱과 어긋났다.

### 1.7.0 — 즐겨찾기 제거, 기본값 확정, 전환 효과 탭

**즐겨찾기 기능을 완전히 제거했다.** 별표를 눌러도 더 자주 나오지 않고 `즐겨찾기만 재생` 필터로만 쓰여 의미가 옅었다. `AppSettings.favoriteMediaUris`·`favoritesOnly`, `MediaRecord.favorite`, `MediaRepository.toggleFavorite`, 슬라이드쇼 별 버튼, 웹 리모컨 favorite 액션을 모두 없앴다. 숨기기는 그대로 둔다.

부수 효과가 하나 있다. 예전에는 별표를 누를 때마다 설정이 바뀌어 **사진 전체를 다시 훑고 재생목록을 다시 짰다.** 이제 그 경로가 사라졌다.

Room `media_items` 테이블의 `favorite` 열은 마이그레이션을 피하려고 남겨 두었다. 쓰이지 않는다.

**기본값을 실제 사용값으로 확정했다.** 새로 설치한 지인이 손대지 않고 바로 쓸 수 있게 하려는 것이다. `Models.kt`와 `SettingsRepositoryImpl` 의 fallback **양쪽을 함께** 고쳐야 한다. 한쪽만 고치면 화면에 잠깐 다른 값이 보인다.

**다만 다음 두 가지는 일부러 기본값에 넣지 않았다.**

- **가족 구성원(`familyMembers`)** — 생년월일은 개인 정보다. 지인 배포용 APK 에 우리 가족 생일이 들어가면 안 된다.
- **테스트로 남은 시간표** — 태블릿에 `12:48~09:51`, 휴식 `6=09:48-09:49` 가 남아 있었다. 실제 운영값인 `07:00~22:00`, 휴식 없음으로 넣었다.

`AppSettingsTest` 가 이 두 가지를 검사한다. 기본값을 바꾸면 이 테스트도 함께 고친다.

**전환 효과를 별도 탭으로 분리했다.** 설정 탭이 7개가 됐다. 탭 번호를 바꿀 때는 `when (tab)` 분기 번호와 `tabs` 목록 순서를 함께 맞춘다.

**음량 조절을 다시 손봤다.** `core/util/LiveVolume.kt`. 드래그 중에는 **디스크에 전혀 쓰지 않고** 임시 StateFlow 로만 소리를 반영한다. 저장은 손을 뗄 때 한 번뿐이다. `MusicPlaybackService` 는 설정과 임시 값을 `combine` 해서 임시 값이 있으면 그쪽을 따른다.

손을 뗀 직후 화면이 옛 값으로 잠깐 되돌아가 손가락이 미끄러진 것처럼 보이던 문제도 고쳤다. 설정이 반영될 때까지 로컬 값을 유지한다.

### 1.6.1 — 음력 생일과 D- 표기

**음력 생일 지원.** `core/util/KoreanLunar.kt`. Android 내장 ICU(`android.icu.util.ChineseCalendar`)로 변환한다. 별도 음력 표를 들고 있지 않아 연도 범위 제한이 없다.

`FamilyMember.lunarBirthday`가 true 면 `birthDate`의 월·일을 **음력 값으로** 해석한다. 저장 형식은 `이름|날짜|알림|L`이며 네 번째 칸이 없으면 양력으로 읽어 예전 데이터와 호환된다.

변환 방식은 그 해 365일을 하루씩 훑어 음력이 일치하는 날을 찾는 것이다. 윤달·평달 규칙을 직접 다루지 않아 틀릴 여지가 적고, 평달을 윤달보다 우선한다. 하루 한 번 계산이라 비용은 무시할 수준이다.

**검증 결과(실기기 API 35).** 설날·추석 5건 모두 일치했다.

```
음력 1/1  2024 -> 2024-02-10  OK
음력 1/1  2025 -> 2025-01-29  OK
음력 1/1  2026 -> 2026-02-17  OK
음력 8/15 2025 -> 2025-10-06  OK
음력 8/15 2026 -> 2026-09-25  OK
```

**주의: 음력은 JVM 단위 테스트로 검증할 수 없다.** `android.icu` 는 기기에만 있다. 변환 로직을 고치면 `KoreanLunar.selfCheck()`를 `SerotoninApplication.onCreate`에서 임시로 호출하고 `SerotoninLunar` 태그 로그로 확인한다. 확인 후에는 호출을 반드시 제거한다.

**한계.** ICU 음력은 중국 표준시 기준으로 삭을 계산해 한국천문연구원 음력과 아주 드물게 하루가 어긋날 수 있다. 생일 용도에는 충분하나 제사처럼 엄격한 용도라면 이 점을 감안한다.

**표기를 D- 방식으로 바꿨다.** `D-3 이태양의 생일` / `D-DAY 오늘은 이태양의 생일입니다`. 음력이면 이름 뒤에 `(음력)`이 붙는다.

`birthdayInYear`가 양력·음력을 모두 처리하므로 생일 당일 판정도 이 함수를 쓴다.

### 1.6.0 — 생일 미리 알림과 시작 체감 속도

**생일 미리 알림.** `FamilyMember`에 `birthdayAlert`를 추가했다. 켜면 생일 3일 전부터 당일까지 사진 위에 예고가 뜨고 생일이 지나면 사라진다. 저장 형식은 `이름|yyyy-MM-dd|1`이며 **세 번째 칸이 없으면 알림 꺼짐으로 읽어** 예전 데이터와 호환된다. 연말·윤년 처리를 포함해 테스트 8건을 추가했다.

같은 사람이 예고와 축하 문구에 동시에 걸리면 예고 쪽만 남긴다.

**시작 시 개수 즉시 표시.** `data/repository/MediaCountCache.kt`. 지난번 사진·음악 개수를 별도 SharedPreferences 에 저장해 두고 홈 화면이 곧바로 띄운다. 스캔이 끝나면 실제 값으로 바뀐다. 갱신 중에는 `최신 목록을 확인하는 중입니다`를 함께 보여 준다.

**주의: 개수를 `AppSettings`(DataStore)에 넣으면 안 된다.** 설정이 바뀌면 미디어 목록 흐름이 다시 도는데, 개수를 거기 저장하면 자기 자신을 무한히 다시 부른다. 그래서 별도 저장소를 썼다.

**음량 드래그 버벅임의 진짜 원인.** `MediaRepositoryImpl.observe`가 설정 **전체**를 구독하고 있었다. 음량을 조금만 움직여도 사진 795장을 다시 훑고 재생목록을 다시 짰다. 목록에 실제로 필요한 세 가지(`favoriteMediaUris`, `hiddenMediaUris`, `favoritesOnly`)만 뽑아 `distinctUntilChanged`로 거른다.

**앞으로 설정 항목을 추가할 때** 미디어 목록과 무관한 값이면 `MediaSettings`에 넣지 않는다. 넣는 순간 그 값이 바뀔 때마다 전체 스캔이 다시 돈다.

### 1.5.2 — 폴더 스캔과 음량 반응 속도

**폴더 스캔을 커서 방식으로 바꿨다.** `FolderScanner.findSupported`가 `DocumentFile.listFiles()` 순회를 쓰고 있었는데, DocumentFile 은 이름·크기·형식·수정시각을 **각각 별도 ContentResolver 질의**로 가져온다. 사진 600장이면 질의가 수천 번이었다.

이제 `DocumentsContract.buildChildDocumentsUriUsingTree` + 필요한 열을 한 번에 받는 커서로 **폴더당 질의 한 번**만 한다. `DocumentFile` 은 루트 존재·권한 확인에만 남겨 두었다.

URI 형식은 그대로다(`buildDocumentUriUsingTree`가 `DocumentFile.uri`와 같은 값을 만든다). 즐겨찾기·숨김 목록에 저장된 URI 가 계속 유효하다.

**동시 중복 스캔을 없앴다.** 홈 화면과 슬라이드쇼가 같은 폴더를 동시에 요구하면 같은 스캔이 두 번 돌았다. 폴더 키마다 `Mutex`를 두어 먼저 시작한 스캔 결과를 함께 쓴다.

실측(태블릿, 사진 795개): 사진 1회 2.3초 + 음악 1회 0.2초. 이전에는 사진 2.6초짜리가 두 번 겹쳐 돌았다. 스캔 시간은 `SerotoninScan` 태그로 로그에 남으므로 나중에 다시 측정할 수 있다.

**음량 드래그 지연 해결.** `VerticalVolumeControl`이 드래그 표본마다 `settingsRepository.update()`를 불러 **설정 전체를 디스크에 쓰고 자동 백업까지 예약**하고 있었다. 이제 드래그 중에는 로컬 값으로 그리고, 저장은 120ms 간격과 손을 뗄 때만 한다.

### 1.5.1 — 다듬기

- 가족 나이 목록에 위·아래 순서 변경 버튼을 넣었다. 사진 위 표시 순서가 이 순서를 따른다.
- `사진 위에 표시할 문구`(`overlayMessage`)를 **화면에서 제거**했다. 설정 입력과 슬라이드쇼 표시를 모두 없앴다. `AppSettings.overlayMessage` 필드와 저장 키는 백업 호환을 위해 남겨 두었으나 더는 쓰지 않는다.
- 전환 효과를 **20종 추가**해 총 36종 + 랜덤이 됐다. 칩은 `Modifier.weight(1f)`로 3칸 균등 배치하고 마지막 줄은 `Spacer`로 채운다. 예전에는 왼쪽으로 쏠려 보였다.
- 슬라이드쇼 좌측 음량 바를 크게 키웠다. 배경 `.12→.46`, 선 두께 `4→10dp`, 손잡이 `5→9dp`, 숫자 `9→15sp`. 너무 옅어 보이지 않는다는 지적을 반영했다.
- `/sdcard/Serotonin_Debug/`(UI 덤프·스크린샷 82MB)를 삭제했다. **태블릿에 임시 파일이 필요하면 `/data/local/tmp`를 쓴다.** `/sdcard` 최상단에 남기지 않는다.

### 1.5.0 — 운영 방식 개편과 설정 화면 재구성

**용어 통일.** `강제 시작`/`강제 종료`/`원래 시간대로 작동`을 각각 **수동 재생 / 수동 정지 / 자동 운영으로 전환**으로 바꿨다. 새 문구를 쓸 때는 `control/PlaybackModeActions.kt`의 `PlaybackModeCopy`를 참조한다.

**모드 전환 로직을 한 곳으로 모았다.** `PlaybackModeActions`(forceRun / forceStop / followSchedule)를 태블릿 화면과 웹 리모컨이 공유한다. `WirelessPhotoUploadServer`의 중복 구현은 제거했다.

**전환 전 안내 필수.** 세 버튼 모두 확인 대화상자를 거친다. 수동 모드가 **직접 해제할 때까지 유지된다**는 점을 반드시 알린다. 2026-08-01에 밤새 수동 재생 상태로 방치된 사고의 재발 방지책이다.

**태블릿 홈에 `운영 방식` 카드 추가.** 현재 모드를 색으로 표시하고(자동 초록 / 수동 재생 주황 / 수동 정지 빨강), 수동 모드일 때 경고를 띄운다. 이전에는 태블릿만 봐서는 수동 모드인지 알 수 없었다.

**설정 화면을 6개 탭으로 재구성.** `사진·영상 / 음악 / 화면 표시 / 시간 예약 / 시스템·권한 / 진단·백업`. 운영 시간과 요일별 휴식은 사진·음악 카드에서 빼내 `시간 예약` 탭으로 모았다. 탭 분기는 파일 순서와 무관하게 `when (tab)`으로 처리하므로 카드를 옮길 필요 없이 분기 번호만 맞추면 된다.

**시간 입력을 휠 방식으로 교체.** `ui/WheelTimePicker.kt`. 직접 입력과 분 단위 버튼은 제거했다. 시·분을 각각 굴려서 맞춘다. 고령 사용자 대상이라 숫자 입력을 없애는 것이 목적이다.

**슬라이드쇼 프리셋 삭제.** `SettingsViewModel.applyPreset`은 남아 있으나 화면에서는 제거했다.

**이미지 로딩 개선.** `core/util/SlideshowImageLoader.kt`. Coil 로더가 아예 설정돼 있지 않아 매번 SAF URI 에서 새로 디코딩했다. 메모리 캐시(가용 30%)와 디스크 캐시(512MB)를 잡고, 다음 3장을 미리 읽어 둔다.

**태블릿 저장소 정리.** `/sdcard` 최상단에 개발 중 남은 UI 덤프·스크린샷 203개(82MB)가 쌓여 있었다. `/sdcard/Serotonin_Debug/`로 옮겼다. **앞으로 태블릿에 임시 파일을 쓸 때는 이 폴더를 쓴다.**

### 1.4.0 신규 기능

**1.4.1 표시 개선** — 사진 위 가족 나이는 가로 구분자 목록이 아니라 한 사람당 한 줄씩 세로로 표시한다. 예: `🎂 이태양 12살`, 다음 줄에 `🎂 이하늘 10살`.

**영상 소리 즉시 전환** — 영상 재생 중 화면 위쪽에 `영상 소리 듣기` 버튼이 뜬다. 이 영상에만 적용되는 임시 설정이며 `AppSettings.videoSoundEnabled`를 바꾸지 않는다. 상태는 `SlideshowScreen`의 `videoSoundOverride`가 갖고 있고 `remember(state.current?.uri)` 라서 슬라이드가 바뀌면 저절로 사라진다.

주의: `VideoSlide`의 `DisposableEffect`를 소리 상태로 키잉하면 안 된다. 플레이어가 해제되어 재생이 끊긴다. 플레이어 해제는 `DisposableEffect(player)`, 음악 정지·재개는 `DisposableEffect(soundEnabled)`로 분리해 두었다.

**영상 진행 바** — 반투명 진행 바를 드래그해 앞뒤로 이동한다. 250ms 간격 폴링으로 위치를 갱신한다.

배치 주의: 진행 바는 **왼쪽 아래**에 둔다. 오른쪽은 달력이, 가운데 아래는 음악 미니 라디오가 차지하므로 둘 다 피해야 한다. 폭은 `fillMaxWidth(.46f)`로 제한해 오른쪽 달력과 겹치지 않게 한다. 아래 여백은 조작 버튼 표시 여부와 음악 블록 표시 여부를 함께 계산한다.

이를 위해 재생 위치를 `VideoSlide` 안에 두지 않고 `VideoProgress`로 `SlideshowScreen`에 올려 보낸다. 영상이 연달아 바뀔 때 이전 영상의 정리 신호가 늦게 도착해 새 영상의 바를 지우는 일이 없도록 `uri`를 함께 넘겨 확인한다.

**사진 확대** — 일시정지 중에만 두 손가락으로 확대·이동한다. 최대 6배이고 확대 상태에서는 켄 번즈를 멈춘다. 재생을 재개하거나 사진이 바뀌면 원래 크기로 돌아온다.

**가족 나이 표시** — `core/util/FamilyAges.kt`. 촬영일 기준 한국식 세는 나이(`촬영연도 - 태어난연도 + 1`)를 계산한다. 저장 형식은 `이름|yyyy-MM-dd`를 `;`로 이어 붙인 문자열이며 `AppSettings.familyMembers`에 넣는다. 아직 태어나기 전이면 표시하지 않는다. 나이 계산에는 날짜 자체가 필요해서 `PhotoLocationResolver.PhotoMetadata`에 `capturedDate`를 추가했다. 테스트는 `FamilyAgesTest.kt` 14건.

**생일 축하 문구** — 오늘이 등록한 가족의 생일이면 사진 위에 문구를 띄운다. `showBirthdayGreeting`으로 끌 수 있다.

**달력 월 이동** — 달력 제목 양옆의 화살표로 지난달·다음달을 본다. 옮긴 상태에서는 `이번 달로` 버튼이 뜨고, **아무것도 누르지 않으면 60초 뒤 자동으로 이번 달로 돌아온다.** 무인으로 켜 두는 액자라서 지난달이 계속 떠 있으면 안 되기 때문이다.

**날씨 확대** — 기본 글자·아이콘 크기를 키우고 최대 배율을 150%에서 300%로 넓혔다. 날씨를 키우면 달력 카드 폭도 함께 넓어진다(`maxOf(scale, weatherWidthScale)`). 폭을 늘리지 않으면 8칸이 눌려 글자가 잘린다.

### 사용 설명서와 도움말 (1.3.0 신규)

- 홈 화면에 `사용 설명서` 버튼을 추가했다. 라우트는 `manual`, 화면은 `ui/ManualScreen.kt`다.
- 8개 탭으로 구성된다: 처음 시작 / 사진·영상 / 음악 / 추억 정보 / 시간 예약 / 화면 보호 / 무선 전송 / 문제 해결
- 각 설정 카드와 홈 화면 주요 카드 제목 옆에 물음표 아이콘을 달았다. 누르면 짧은 설명 대화상자가 뜬다.
- 공용 컴포넌트는 `ui/Common.kt`의 `HelpBadge(title, description)`다.
- 물음표에 쓰는 문구는 `ManualScreen.kt`의 `object HelpText`에 모아 두었다. 매뉴얼 본문과 표현을 맞춘다.
- 대상 독자가 고령층이므로 전문 용어를 쓰지 않고 쉬운 말로 쓴다. 기존 문구를 고칠 때도 이 기준을 유지한다.

물음표를 새로 달 때는 `SettingsCard("제목", HelpText.XXX) { ... }` 형태로 두 번째 인자에 설명을 넘긴다.

### 공유·오류 보고

- APK를 Android 공유 시트 및 이메일로 보낼 수 있다.
- 음악 포함 공유 옵션이 있다.
- 오류 로그를 사용자가 지정한 이메일 주소로 보낼 수 있다.
- 오류 보고에 원본 사진·영상·음악은 포함하지 않는다.

## 5. 2026-07-31에 새로 구현한 부팅 복구

관련 파일:

- `receiver/BootReceiver.kt`
- `receiver/BootRecoveryReceiver.kt`
- `core/util/BootPlaybackEvaluator.kt`
- `diagnostics/BootDiagnostics.kt`
- `core/util/BootPlaybackEvaluatorTest.kt`

동작:

1. `BOOT_COMPLETED`, `USER_UNLOCKED`, `MY_PACKAGE_REPLACED`, 시간/시간대 변경 이벤트를 받는다.
2. 예약 알람과 상태 알림을 다시 등록한다.
3. 전체 기능이 종료된 상태라도 휴대폰 원격 서버는 다시 시작해 원격 재가동을 기다린다.
4. `부팅 후 자동 시작` 옵션이 켜져 있으면 AlarmManager로 10초 뒤 복구를 예약한다.
5. 복구 시 사진과 음악을 각자의 운영 시간 및 요일별 휴식 시간에 따라 독립 판정한다.
6. `RULES`, `FORCE_RUNNING`, `FORCE_STOPPED` 모드를 반영한다.
7. 사진이 활성 상태면 잠금 화면 위로 슬라이드쇼를 띄우고, 음악이 활성 상태면 음악 service를 시작한다.
8. 별도 `files/diagnostics/boot.log`에 수신·예약·성공·실패를 기록한다.
9. 이 부팅 로그는 오류 이메일 보고서에도 포함된다.

설정 화면의 운영 시간과 모든 요일별 휴식 시간은 이제 다음 두 방식으로 편집한다.

- `06:05` 또는 `0605` 직접 입력
- `−30분`, `−1분`, `+1분`, `+30분` 버튼

실기기에서는 `MY_PACKAGE_REPLACED` 이벤트로 동일 복구 경로를 검증했다. 정확히 10초 뒤 슬라이드쇼, 음악, `RemoteControlService`가 모두 실행됐고 성공 로그가 기록됐다. 글로벌 롬 부팅 오류 위험 때문에 실제 재부팅 테스트는 아직 하지 않았다.

마지막 테스트 당시 저장된 재생 모드는 `FORCE_RUNNING`이었다. 2026-07-31에 `RULES`로 되돌렸으므로 이제 시간표 테스트가 가능하다.

## 6. 글로벌 롬/부팅 오류 — 매우 중요

사용자가 밤에 태블릿을 켜 둔 상태로 두었는데, 아침에 다음 오류 화면을 발견했다.

```text
The current system is not compatible with the hardware.
The device will power off automatically.
```

사용자가 아침에 직접 재부팅하여 Android로 돌아왔다. 따라서 오늘 `07:33`의 `reboot` 기록은 오류 발생 원인이 아니라 오류 후 사용자가 수행한 복구 재부팅이다. 오류 직전에 태블릿이 스스로 재부팅했는지, 전원 순간 차단이 있었는지는 확정되지 않았다. Android 이전 단계에서 실패한 부팅은 Android `SYSTEM_BOOT` 기록에 남지 않는다.

확인된 하드웨어/롬 불일치:

- 보안 하드웨어 식별: `vendor.soter.teei.googlekey.model=TB365FC`
- 보드 ID: `PCBA-PRC_WIFI_01-PVT-0-`
- 하드웨어 SKU 정보: `PRC_WIFI_01`
- 현재 Android/ROM: `TB361FU_ROW_OPEN_USER_M1317.3_V_ZUI_17.0.10.231_ST_251115`
- 현재 표시 지역: ROW/KR
- 부트로더 잠김, verified boot green

즉 실제 기기는 중국 내수 `TB365FC`이고 현재 시스템은 글로벌 `TB361FU_ROW`다.

플래싱 증거:

- `C:\Users\apath\Downloads\LPMBox-v3.1.1-win-x86-x64\logs\LPMBox_prc_row_install_2026-07-29_17-37.txt`
- 위 로그는 플래싱 전 `model: TB365FC`, `region: PRC`를 확인한 뒤 TB361FU ROW를 설치하고 proinfo 국가 코드를 `CNXX → KRXX`로 변경한 기록이다.
- proinfo 백업: `C:\Users\apath\Downloads\LPMBox-v3.1.1-win-x86-x64\backup\proinfo`
- 글로벌 롬 작업 이미지: `C:\Users\apath\Desktop\image`
- LPMBox 작업 scatter에서 `lk_a`, `dtbo_a`만 다운로드되고 `lk_b`, `dtbo_b`는 다운로드하지 않도록 되어 있었다. 다만 B 슬롯은 원래 PRC 파일이 남아 있을 가능성이 있어 이것만으로 오류 원인을 확정하지 않는다.

### 2026-07-31 추가 분석 — A/B 슬롯 불일치 (유력 가설)

플래싱 로그 전문을 다시 읽어 슬롯별로 무엇이 기록됐는지 정리했다.

- 로그 54~56행: ROW의 `lk`/`dtbo`를 제거하고 TB365FC(PRC)의 `lk`, `dtbo`를 내려받아 **`lk_a`, `dtbo_a`만** image 폴더로 복사했다.
- SPFT가 실제로 기록한 A 슬롯: `scp_a`, `lk_a`, `boot_a`, `vendor_boot_a`, `init_boot_a`, `dtbo_a`, `tee_a`, `connsys_bt_a`, `logo_a`
- SPFT가 실제로 기록한 B 슬롯: `scp_b`, `boot_b`, `vendor_boot_b`, `connsys_bt_b`, `logo_b`, `tee_b`, `init_boot_b`
- **B 슬롯에는 `lk_b`와 `dtbo_b`가 기록되지 않았다.** 즉 B 슬롯은 공장 PRC 시절 `lk_b`/`dtbo_b` + ROW `boot_b`/`vendor_boot_b`/`init_boot_b`/`tee_b` 조합이다.
- LPMBox의 `tools\TB365FC` 폴더에는 `lk_a`, `lk_b`, `dtbo_a`, `dtbo_b` 네 개의 파일명이 모두 있다. 그러나 아래 **경고**를 반드시 먼저 읽을 것.
- `Desktop\image\lk_a`(SHA256 `6C4A3F76…18A`)는 `tools\TB365FC\lk_a`와 동일하다. A 슬롯에 TB365FC lk가 들어간 것은 확실하다.
- `lk_a`와 `lk_b`, `dtbo_a`와 `dtbo_b`는 서로 해시가 다르다(슬롯 전용 이미지). 따라서 A용 파일을 B에 그대로 쓰면 안 된다.

가설: 부트로더가 어떤 이유로 B 슬롯으로 폴백하면 공장 PRC `lk_b`가 ROW 시스템을 검사하게 되어 `The current system is not compatible with the hardware` 화면과 자동 종료가 발생한다. 사용자가 수동으로 전원을 다시 넣으면 A 슬롯으로 돌아와 정상 부팅된다. 이는 아침 증상 및 복구 양상과 일치한다.

아직 확정된 것은 아니다. 확정하려면 슬롯 폴백이 실제로 일어났다는 증거가 필요한데, 기기에 `bootctl` 바이너리가 없고 부트로더가 잠겨 있어 현재 상태에서는 슬롯 재시도 카운터를 읽을 수 없다.

### 경고 — B 슬롯 lk/dtbo 플래싱은 절대 하지 말 것 (2026-07-31 검증 완료)

한때 "`tools\TB365FC\lk_b`, `dtbo_b`를 B 슬롯에 기록해 양쪽 슬롯을 일치시킨다"는 저침습 대응을 검토했다. **이 방안은 폐기됐다.** 실행 직전 바이트 단위로 검증한 결과:

| 파일 | 크기 | 0이 아닌 바이트 |
|---|---|---|
| `lk_a` | 16,777,216 | 2,099,159 (12.51%) |
| `lk_b` | 16,777,216 | **0 (0.00%)** |
| `dtbo_a` | 8,388,608 | 129,088 (1.54%) |
| `dtbo_b` | 8,388,608 | **0 (0.00%)** |

- `lk_b`와 `dtbo_b`는 **전체가 0인 빈 자리표시자 파일**이다.
- `lk_a`는 오프셋 0에 MTK 이미지 헤더 매직 `0x58881688`, 오프셋 8에 파티션명 문자열 `lk`를 갖는 정상 이미지다. `lk_b`에는 헤더조차 없다.
- 이 파일을 B 슬롯에 기록하면 B 슬롯 부트로더가 0으로 지워진다. 현재는 B 슬롯 폴백 시 오류 화면 후 종료에 그치지만, 기록 후에는 lk 자체가 사라져 **복구 불가능한 벽돌**이 될 수 있다.
- LPMBox가 `lk_a`, `dtbo_a`만 복사·기록한 것은 결함이 아니라 의도된 동작으로 보인다. B 슬롯 파일은 실재하지 않는다.

### 정정 — B 슬롯에 쓸 내용은 이미 있다 (2026-07-31 추가 확인)

위 표 때문에 한때 "정상 TB365FC `lk_b`/`dtbo_b` 이미지를 외부에서 구해야 한다"고 정리했으나 이는 틀렸다. 작업용 scatter의 EMMC A/B 쌍 21개를 전수 비교한 결과:

- `boot`, `tee`, `vbmeta`, `vbmeta_system`, `vbmeta_vendor`, `init_boot`, `vendor_boot`, `logo`, `scp`, `gz`, `mcupm`, `sspm`, `spmfw`, `vcp`, `dpm`, `pi_img`, `connsys_*` 등 **19쌍 전부가 A와 B에 동일한 파일을 참조한다.**
- 예외는 `lk`(`lk_a`/`lk_b`)와 `dtbo`(`dtbo_a`/`dtbo_b`) 둘뿐인데, 이는 LPMBox가 TB365FC 대체를 위해 슬롯별 파일명으로 분리한 결과다.

즉 MTK A/B에서 `lk_b`는 `lk_a`와 같은 바이트를 다른 주소에 쓰는 것이다. 별도의 "TB365FC lk_b 이미지"는 존재하지 않는다. B 슬롯에 써야 할 내용은 이미 디스크에 있다.

| 쓸 파일 | SHA256 앞자리 | 대상 파티션 | 주소 / 크기 |
|---|---|---|---|
| `C:\Users\apath\Desktop\image\lk_a` | `6C4A3F76…` | `lk_b` | `0x3df80000` / `0x1000000` |
| `C:\Users\apath\Desktop\image\dtbo_a` | `38E289C1…` | `dtbo_b` | `0x48780000` / `0x800000` |

이 바이트들은 현재 A 슬롯에서 verified boot green으로 동작이 입증된 내용이므로, 외부에서 미검증 이미지를 구해오는 것보다 안전하다.

주의: 전체가 0인 `tools\TB365FC\lk_b`, `dtbo_b`를 쓰면 안 된다는 위의 경고는 그대로 유효하다. scatter를 편집할 때 `lk_b`의 `file_name`을 `lk_b`가 아니라 **`lk_a`로** 지정해야 한다(`dtbo_b`도 마찬가지로 `dtbo_a`).

글로벌 롬 원본 폴더는 이 목적에 쓸 수 없다. 거기에 있는 것은 ROW(TB361FU) `lk.img`/`dtbo.img`이고, 이는 애초에 하드웨어 불일치를 일으키는 쪽이다. LPMBox가 작업 중 그 두 파일을 작업 폴더에서 삭제하기도 했다(로그 54행).

### 기기는 eMMC가 아니라 UFS다 (2026-07-31 확인)

scatter에 `EMMC`와 `UFS` 두 섹션이 각각 75개 파티션으로 들어 있어 어느 쪽이 유효한지 반드시 확인해야 한다. 실측 결과 이 기기는 **UFS**다.

- `ro.boot.boot_devices = bootdevice, soc/112b0000.ufshci, 112b0000.ufshci`
- `/sys/block/sda`는 있고 `/sys/block/mmcblk0`은 없다
- `ro.boot.hardware = mt8755` (롬/scatter 표기는 MT6835)

파티션 매핑 (전부 `sdc` = UFS LU2):

| 파티션 | 블록 장치 |
|---|---|
| `lk_a` | `/dev/block/sdc28` |
| `lk_b` | `/dev/block/sdc52` |
| `dtbo_a` | `/dev/block/sdc32` |
| `dtbo_b` | `/dev/block/sdc58` |
| `vbmeta_a` | `/dev/block/sdc7` |
| `vbmeta_b` | `/dev/block/sdc10` |

따라서 scatter를 편집할 때는 **UFS 섹션**의 항목을 활성화해야 한다. EMMC 섹션을 건드리면 무의미하거나 위험하다. 파티션 크기는 root 권한이 없어 `/sys/class/block/*/size`를 읽지 못했다.

### 준비된 작업물 (2026-07-31, 아직 실행 안 함)

`C:\Users\apath\Desktop\slotB_fix\`

- `slotB_scatter.xml` — 150개 파티션 중 UFS `lk_b`, `dtbo_b` **2개만** `is_download=true`. `lk_b`의 `file_name`은 `lk_a`, `dtbo_b`의 `file_name`은 `dtbo_a`로 지정했다.
- `lk_a` (SHA256 `6C4A3F76…218A`, MTK 매직 `0x58881688` 확인, 0아닌 바이트 2,099,159)
- `dtbo_a` (SHA256 `38E289C1…B68B`, DTBO 매직 `0xD7B7AB1E` 확인, 0아닌 바이트 129,088)
- `download_agent\` (`DA_BR.bin`, `da.auth`)
- `작업절차.md` — 단계별 절차, 검증 지점, 중단 조건

검증 완료: `lk_a`, `dtbo_a`, `preloader`, `super`, `userdata`, `vbmeta_*`, `boot_*` 모두 EMMC/UFS 양쪽에서 `false`다. 현재 부팅 슬롯 A는 건드리지 않는다.

### 실행 결과 — 2026-07-31 완료

B 슬롯 `lk_b`, `dtbo_b` 기록을 SPFlashToolV6로 실행했고 성공했다.

확인된 결과:

- 플래싱 성공
- 태블릿 정상 부팅
- 앱 자동 실행 및 재생 복구 확인
- 아침의 `The current system is not compatible with the hardware` 화면은 나오지 않음
- **이번이 롬 변환 이후 첫 정식 재부팅이었고 통과했다.** 그동안 `MY_PACKAGE_REPLACED`로만 검증했던 부팅 복구 경로가 실제 재부팅에서 처음 검증됐다.

작업 후 ADB 실측값:

| 항목 | 값 |
|---|---|
| `ro.boot.slot_suffix` | `_a` (변동 없음) |
| `ro.boot.verifiedbootstate` | `green` |
| `ro.boot.flash.locked` | `1` |
| `ro.boot.bootreason` | `PowerKey` |
| DCIM | 509개 (변동 없음) |
| Music | 13개 (변동 없음) |
| 재생 모드 | `RULES` 유지 |

실제 재부팅 시 `boot.log` 기록:

```text
10:07:44 부팅 이벤트 수신 | action=android.intent.action.BOOT_COMPLETED operations=true autoStart=true
10:07:44 복구 예약 | trigger=android.intent.action.BOOT_COMPLETED delayMs=10000
10:07:54 부팅 복구 실행 | trigger=android.intent.action.BOOT_COMPLETED mode=RULES photo=true music=true
```

로그에 부팅이 두 번(10:07, 10:14) 남아 있는데 각각 플래싱 후 자동 부팅과 USB 분리 후 수동 전원 투입이다. 자발적 재부팅이 아니다.

#### 아직 확정되지 않은 것

B 슬롯을 A와 일치시켰으므로 슬롯 폴백 시나리오에 대한 보험은 확보했다. 그러나 **아침 오류의 원인이 슬롯 폴백이었다는 것은 여전히 미확정이다.** 증상이 재발하지 않는다고 해서 증명되는 것은 아니다(원래도 매일 발생하지 않았다). 증상이 재발하면 원인이 다른 곳에 있다는 뜻이므로 TB365FC 공장 롬 복원을 다시 검토한다.

## 6-1. 2026-08-01 재발 — 슬롯 폴백 가설 폐기

B 슬롯을 고친 다음 날 아침 **같은 오류 화면이 다시 나왔다.** 따라서 A/B 슬롯 불일치는 원인이 아니었거나 최소한 유일한 원인이 아니다. 이 방향은 더 파지 않는다.

수집한 사실:

| 항목 | 값 |
|---|---|
| 앱 `boot.log` | 07-31 15:16 이후 **08-01 09:14까지 부팅 기록 없음** |
| `shared_prefs/playback_mode.xml` 수정 | **07-31 22:46** (`FORCE_RUNNING` 기록) |
| 08-01 부팅 | 09:14:52, `bootreason=reboot`, slot `_a`, verifiedboot `green` |
| 롬 | `ZUI_17.0.10.231_ST` 변동 없음, OTA 비활성 유지 |
| Lenovo 자동 전원 예약 | 없음 (`dumpsys alarm`에 해당 항목 없음) |
| 배터리 | 100%, USB 급전 중 |

해석:

- 07-31 22:46에 누군가 재생을 강제 시작(`FORCE_RUNNING`)했다. 사진 운영 시간은 07:00~22:00이므로 이 시점부터 시간표를 무시하고 밤새 계속 재생하는 상태였다.
- 그 뒤 아침까지 **정상 부팅 기록이 하나도 없다.** 즉 밤사이 재부팅이 있었다면 그 부팅은 Android까지 오지 못했다.
- 최초 사고와 이번 사고 모두 **밤새 켜 둔 다음 날 아침**에 발생했다. 상관관계일 뿐 인과는 아니지만 공통점이다.

확인 불가:

- 부트로더/커널 단계 로그(`/sys/fs/pstore`, `/data/system/shutdown-checkpoints`)는 root 권한이 없어 읽을 수 없다. 실제 종료·실패 원인은 현재 구성으로는 회수할 수 없다.
- `bootreason=reboot`가 나왔는데 콜드 부팅이면 `PowerKey`여야 한다. MTK의 bootreason은 신뢰도가 낮아 이것만으로 판단하지 않는다.

남은 결론:

근본 원인은 그대로 **TB365FC 하드웨어에 TB361FU_ROW 시스템**이라는 불일치다. Lenovo 자체 검사가 부팅 단계에서 걸리는 것이므로 앱으로는 우회할 수 없다. 안정적인 해결은 하드웨어와 맞는 PRC 롬 복원뿐이며, 이는 다음을 요구한다.

1. 차단 목록에 없는 TB365FC PRC 이미지 확보 (로컬 `ZUXOS_1.1.10.122`는 차단 대상이라 사용 불가)
2. 전체 백업 후 공장 초기화

임시 완화책(근거는 약함): 밤새 강제 재생을 피하고 `RULES`로 두어 22:00에 정지시킨다. 두 번의 사고가 모두 밤샘 운영 뒤였다는 점 때문이며 인과가 증명된 것은 아니다.

## 6-2. 보유 롬 이미지 (2026-08-01 저녁 실사)

`C:\Users\apath\Desktop\글로벌룸\` 에 세 폴더가 있다. **하나는 롬이 아니고 하나는 손상돼 있다.**

### `TB361FU_ROW_ZUI_17.0.10.231-001` — 글로벌 롬, 그대로는 못 쓴다

현재 기기 빌드와 같은 ROW 패키지다. `preloader_cava_row_wifi.bin`, `super.img`(6,958MB) 등 주요 이미지는 있다. 다만 두 가지 문제가 있다.

- **`image\lk.img` 와 `image\dtbo.img` 가 없다.** `mtk_unsigned_images\lk.img`(서명 안 된 것)만 있다. LPMBox 가 변환 작업 중 지운 흔적이므로 **원본이 아니라 작업하다 만 폴더**다
- **파일 이름 끝 2글자가 잘려 있다.** `MT6835_Android_scatter.x`(→`.xml`), `MT6835_Android_scatter.t`(→`.txt`), `installed-files-ramdisk.t`, `installed-files-vendor.t`. 크기는 정상이라 내용은 멀쩡하다. 이대로는 SPFlashTool 이 scatter 를 못 찾는다

### `TB361FU-20260801T054801Z-1-003` — 롬이 아니다

안에 파일이 두 개뿐이고 **바이트까지 동일**하다(SHA256 같음, 각 119,141바이트, 확장자 없음). 이름은 `PRC = China ROM (...)`, `ROW = Global ROM (...)` 인데 내용은 `09/07 17:39:22.41 RECV : FD F6 C1 F2 ...` 형태의 시리얼 통신 헥사 덤프다. 펌웨어도 scatter 도 없다. **이름만 라벨이고 알맹이는 엉뚱한 로그다.**

### `TB365FC_PRC_ZUXOS_1.1.10.122-002` — 셋 중 유일하게 온전하다

하드웨어와 맞는 PRC 공장 롬이다. `lk.img`, `dtbo.img`, `preloader_cava_prc_consumer_wifi.bin`, `MT6835_Android_scatter.xml`(이름 정상), `da.auth`, `DA_BR.bin`, `super.img`(7,436MB) 가 모두 있다. 최종 복구용은 이것이다.

preloader 이름이 하드웨어 짝을 가른다 — ROW 는 `row_wifi`, PRC 는 `prc_consumer_wifi`.

### LPMBox 가 3.1.2 로 올라갔다

`글로벌룸\LPMBox-v3.1.2-win-x86-x64\`. 이전 버전의 `tools\block_firmware.ini` 와 `tools\TB365FC` 폴더가 **사라졌고** `tools\download` 만 비어 있다.

`lpmbox.exe` 안에 `block_firmware`(2건), `blocked`(14건) 문자열은 남아 있으나 **`ZUXOS_1.1.10.122` 는 하드코딩돼 있지 않다.** 차단 목록을 실행 시점에 원격으로 받아오는 구조로 보인다. **따라서 1.1.10.122 가 아직 차단인지는 실행해 봐야 안다.** 3.1.1 기준으로는 차단이었다.

#### SPFlashToolV6 조작에서 막혔던 지점 (다음에 반복하지 말 것)

1. **`Download-XML` 칸에 scatter를 직접 넣으면 안 된다.** `download_agent\flash.xml`을 넣어야 하고 scatter는 그 안의 `<scatter>` 항목으로 따라온다. scatter를 직접 넣으면 `... is invalid. Please select the ./download_agent/flash.xml in the load.` 오류가 난다.
2. `Authentication File` 칸에는 `download_agent\da.auth`를 넣는다.
3. `flash.xsd`는 `contact` 요소를 **필수**로 요구한다. 빠뜨리면 invalid 오류가 난다.
4. `flash.xml`은 **BOM 없는 UTF-8**로 기록해야 한다. PowerShell `Out-File -Encoding utf8`은 BOM을 붙이므로 `[IO.File]::WriteAllText`에 `UTF8Encoding($false)`를 쓴다.
5. **UFS 섹션만 활성화하면 파티션 목록이 비어 보인다.** 기기 미연결 상태에서는 SPFT가 저장장치를 판별하지 못해 EMMC 섹션을 표시하기 때문이다. 원본 LPMBox scatter도 양쪽 섹션을 모두 활성화해 두었다(활성 88개 = 44 × 2 섹션, 로그의 `(n/44)` 표기와 일치). **EMMC와 UFS 양쪽에 같은 파티션을 활성화**해야 목록에 뜬다.
6. `Download Only` 모드 드롭다운은 XML 로드 **후에** 나타난다.

#### 물리 작업에서 막혔던 지점

- **플래싱 직후 태블릿이 전원 버튼에 반응하지 않는다.** USB 케이블이 연결된 상태에서는 전원이 켜지지 않는다. **USB를 뽑으면 즉시 켜진다.** 벽돌로 오인하기 쉬우니 반드시 케이블부터 뽑아볼 것.
- PreLoader 포트는 꺼진 기기에 USB를 **꽂는 순간** 1~2초만 나타난다. 따라서 `Download`를 먼저 누르고(대기 상태) 그 다음에 케이블을 꽂아야 한다. 미리 연결해 두면 안 잡힌다.
- 재부팅하면 무선 디버깅이 꺼진다. 재연결하려면 USB로 붙이거나 설정에서 다시 켜야 한다.

#### 위험했던 지점 (사고 직전에 발견)

`download_agent` 폴더를 통째로 복사하면 원본 `LPMBox_flash.xml`이 딸려온다. 이 파일은 **원본 전체 scatter**(활성 88개, `preloader`·`super`·`userdata` 포함)를 가리킨다. 작업 폴더에 `flash.xml`과 나란히 놓여 있으면 잘못 선택해 전체 롬 플래싱 + 데이터 초기화가 일어날 수 있다. 스테이징 폴더에서는 반드시 삭제할 것.

참고로 scatter의 `lk_b`는 `physical_start_addr=0x3df80000 / size=0x1000000`, `dtbo_b`는 `0x48780000 / 0x800000`이며 원본 scatter에서 둘 다 `is_download=false`다. 반면 `vbmeta_b`는 `is_download=true`라 최초 설치 때 ROW `vbmeta.img`가 이미 기록됐다(로그에 출력만 안 됐다). 즉 A 슬롯이 "TB365FC dtbo + ROW vbmeta" 조합으로 verified boot green이므로, AVB 자체는 걸림돌이 아니다.

또한 부트로더가 잠겨 있어(`ro.boot.flash.locked=1`) fastboot 플래싱은 거부된다. 어떤 롬 작업이든 MediaTek PreLoader + SPFlashToolV6(DA 모드) 경로가 필요하며, 이는 태블릿 전원 종료와 USB 케이블 연결, 키 조합에 의한 PreLoader 진입이 필요하다. 현재 태블릿은 무선 ADB로만 연결돼 있어 원격에서는 착수 자체가 불가능하다.

### 2026-07-31 현재 기기 상태 (읽기 전용 확인)

- `ro.boot.slot_suffix = _a` (현재 A 슬롯 부팅 중)
- `ro.boot.bootreason = reboot` — 이번 부팅은 정상 소프트웨어 재부팅이고 커널 패닉/워치독 흔적이 없다. 아침의 사용자 복구 재부팅과 일치한다.
- `ro.boot.verifiedbootstate = green`, `ro.boot.flash.locked = 1`
- `vendor.soter.teei.googlekey.model = TB365FC`
- `ro.boot.hardware.sku = CMIT_ID-LSSIV-2024` (CMIT는 중국 공신부 인증 ID로 PRC 하드웨어를 뒷받침한다)
- `ro.boot.board_id`는 현재 빈 값으로 읽힌다. 위쪽에 기록된 `PCBA-PRC_WIFI_01-PVT-0-`는 다른 경로에서 얻은 값이므로 재확인이 필요하다.
- `ro.serialno = HA2DBA0G`, 빌드 날짜 `2025-11-15`

### PRC 복원 이미지 차단 여부 확인

`C:\Users\apath\Downloads\LPMBox-v3.1.1-win-x86-x64\tools\block_firmware.ini` 실제 내용:

```text
# PRC (China ROM)
TB375FC: ZUI_17.5.10.103_ST
TB365FC: ZUXOS_1.1.10.122_ST
TB335FC: ZUXOS_1.5.10.172_ST
```

- 로컬에 있는 `C:\Users\apath\Downloads\글로벌룸\TB365FC_PRC_ZUXOS_1.1.10.122-001`은 **차단 목록에 정확히 해당한다.** 이 이미지로 PRC 복원을 시도하면 안 된다.
- 반대로 현재 설치된 ROW `ZUI_17.0.10.231_ST`는 차단 목록에 없다(로그 10행에서도 확인).
- 따라서 PRC 복원을 선택한다면 Lenovo 공식 Software Fix에서 시리얼 기준의 다른 TB365FC 빌드를 먼저 확보해야 한다.

추가 확인:

- `com.lenovo.ota`는 `disabled_user` 상태다.
- `auto_update_system=0`, `ota_disable_automatic_update=1`이다.
- 현재 Lenovo 자동 전원 끄기/켜기 예약(`TimerSwitch`)에 해당하는 AlarmManager 항목은 없다.
- 배터리는 오류 후 확인 당시 100%였고 USB 충전 중이었다.
- pstore/커널 패닉 흔적은 남아 있지 않았다.
- 그러므로 오류 직전 재부팅의 직접 트리거는 아직 미확정이다.
- 그러나 부팅 화면에서 멈추는 직접 원인은 TB365FC 하드웨어와 TB361FU ROW의 불일치일 가능성이 매우 높다.
- 앱은 Android가 정상 부팅된 후에만 복구할 수 있으므로 이 화면을 앱 코드로 우회할 수 없다.

공식 참고:

- Lenovo 동일 오류 안내: <https://support.lenovo.com/ai/en/solutions/ht512845>
- Lenovo Software Fix 안내: <https://support.lenovo.com/in/en/solutions/HT102605>

안정성을 최우선으로 하는 최종 해결책은 하드웨어와 일치하는 `TB365FC` 공장 PRC 롬 복원이다. 하지만 공장 초기화와 데이터 삭제가 발생하므로 사용자 승인 전 실행 금지다. 또한 로컬에 있는 `TB365FC_PRC_ZUXOS_1.1.10.122-001` 버전은 현재 LPMBox의 `block_firmware.ini`에 차단 버전으로 표시되어 있으므로 검증 없이 사용하지 않는다. 가능하면 Lenovo 공식 Software Fix에서 시리얼/원래 모델에 맞는 이미지를 다시 확인한다.

## 7. 롬 작업 전 필요한 백업

마지막 측정 기준:

- `/sdcard/DCIM`: 약 6.0GB
- `/sdcard/Music`: 약 580MB
- `/sdcard/Movies`: 거의 비어 있음
- PC C: 여유 공간: 약 518GB

롬 복원 승인을 받으면 먼저 다음을 백업하고 실제 파일 수/해시/복원 가능 여부를 검증한다.

1. DCIM 사진·영상
2. Music 음악
3. 앱 APK
4. 앱 DataStore, Room DB, shared preferences, 부팅/오류 로그
5. 등록 폴더 목록과 현재 설정 JSON
6. LPMBox proinfo 백업을 별도 안전 폴더에 한 번 더 복사

백업 검증 전에는 공장 초기화나 플래싱을 시작하지 않는다.

## 8. 다음 작업 우선순위

1. 사용자가 글로벌 롬 유지 또는 TB365FC PRC 공장 롬 복원 중 무엇을 선택하는지 확인한다.
2. PRC 복원을 선택하면 데이터 초기화 사실을 다시 명시적으로 확인하고 전체 백업부터 수행한다.
3. 복원 후 앱 `1.2.20` 이상을 재설치하고 한국어 앱 UI, 권한, 원격 업로드, 일정, 미디어 폴더를 복구한다.
4. 안정된 롬에서 실제 재부팅 테스트를 수행한다.
5. 부팅 후 10초 복구 로그, 잠금 화면 슬라이드쇼, 음악, 원격 서버, 다음 예약을 각각 검증한다.
6. 최소 하룻밤 무인 테스트 후 아침 상태와 부팅 로그를 확인한다.

## 9. 테스트 파일

- `app/src/test/java/com/serotonin/imageslider/core/util/ScheduleEvaluatorTest.kt`
- `app/src/test/java/com/serotonin/imageslider/core/util/WeeklyBreakScheduleTest.kt`
- `app/src/test/java/com/serotonin/imageslider/core/util/BootPlaybackEvaluatorTest.kt`
- `app/src/test/java/com/serotonin/imageslider/core/util/PresenceTimeoutTest.kt`
- `app/src/test/java/com/serotonin/imageslider/core/util/PlaylistPlannerTest.kt`
- `app/src/test/java/com/serotonin/imageslider/domain/model/AppSettingsTest.kt`

모든 일정·휴식·부팅 변경 후 최소한 `testDebugUnitTest`와 `assembleDebug`를 다시 실행한다.

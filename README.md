<div align="center">

<img alt="상황판: 남는 폰을 책상 위 상시 화면으로" src="docs/assets/banner-ko.png" width="100%">

<br>

**남는 안드로이드 폰을 책상에 세워 두고 계속 켜 두는 화면**<br>
시계와 날씨, 오늘 일정은 늘 보이고, 옆 칸에는 경기 스코어와 PC 상태, 뉴스 제목이 차례로 올라옵니다.

[![릴리스](https://img.shields.io/github/v/release/HPotty36/deskboard?style=flat-square&color=E63B24&label=release)](https://github.com/HPotty36/deskboard/releases/latest)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3A3A3A?style=flat-square&logo=android&logoColor=white)](#설치)
[![화면](https://img.shields.io/badge/%ED%99%94%EB%A9%B4-%EA%B0%80%EB%A1%9C%20%C2%B7%20%EC%84%B8%EB%A1%9C-62D98B?style=flat-square)](#화면)
[![저장](https://img.shields.io/badge/%EC%A0%80%EC%9E%A5-%EA%B8%B0%EA%B8%B0%EC%97%90%EB%A7%8C-7A7A7A?style=flat-square)](#저장과-인터넷)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-161616?style=flat-square&logo=kotlin&logoColor=white)](#직접-빌드하기)

[**APK 받기**](https://github.com/HPotty36/deskboard/releases/latest) · [설치](#설치) · [화면](#화면) · [PC 상태 프로그램](#pc-상태-프로그램) · [디자인](DESIGN.md) · [직접 빌드하기](#직접-빌드하기) · [English](README.en.md)

</div>

## 설치

1. [릴리스](https://github.com/HPotty36/deskboard/releases/latest)에서 `deskboard-x.y.z.apk`를 받아 엽니다.
2. 브라우저나 파일 앱에 "알 수 없는 앱 설치"를 허용하라는 안내가 나오면 허용합니다.
3. 앱을 열고 오른쪽 아래 **설정**을 눌러 캘린더 주소를 붙여 넣습니다.

Android 8.0 이상에서 동작합니다. 다음 버전부터는 [앱 안에서 업데이트](#앱-안에서-업데이트)합니다.

### 설정에 넣을 것

| 칸 | 넣을 것 |
|---|---|
| 구글 캘린더 비공개 주소 | 구글 캘린더 웹 → 설정 → 캘린더 선택 → **iCal 형식의 비공개 주소**. 여러 개는 한 줄에 하나씩 |
| TickTick 구독 주소 | ticktick.com → 설정 → **캘린더 구독**에서 만든 주소 |
| PC 주소 | [PC 상태 프로그램](#pc-상태-프로그램)을 켠 PC의 IP. 비우면 PC 카드가 나오지 않습니다 |
| 날씨 | 지역 이름과 위도, 경도. 처음 값은 서울입니다 |
| 뉴스 | `이름\|RSS 주소`를 한 줄에 하나씩. 처음 값은 구글 뉴스의 주요·국제·경제·기술 |

주소 칸마다 **붙여넣기**와 **연결 확인** 단추가 있어서, 저장하기 전에 주소가 맞는지 볼 수 있습니다.

> [!WARNING]
> 캘린더 비공개 주소와 TickTick 구독 주소는 **그 주소만 알면 누구나 일정을 읽을 수 있습니다.** 앱은 이 주소를 폰 안에만 저장하고, `https://` 주소만 받습니다. 설정 화면은 캡처가 막혀 있습니다.

## 화면

### 늘 보이는 것
시계, 날짜, 날씨 한 줄, 오늘 일정과 할 일입니다. 다음에 올 일정 하나만 굵게 쓰고, 끝난 일정부터 줄입니다. 자리가 남으면 내일 일정이 이어집니다.

화면은 출발 안내판처럼 그렸습니다. 시각은 고정폭 글꼴로 쓰고, 일정과 경기는 한 줄에 하나씩 줄무늬 표에 올립니다.

가로로 놓으면 빨간 세로줄 왼쪽에 시계와 날짜, 날씨가, 오른쪽에 일정 표와 카드 한 장이 놓입니다. 세로로 세우면 위에서부터 시계, 빨간 줄, 일정 표, 카드 순서입니다. 설정에서 방향을 고정할 수 있습니다.

### 돌아가는 카드
경기, PC, 뉴스 순으로 돌고, 보여 줄 것이 없는 카드는 건너뜁니다. 카드를 누르면 다음으로 넘어갑니다.

- **경기**: 한 경기면 점수를 크게, 여러 경기면 한 줄에 한 경기씩 시각, 두 팀, 리그를 적은 표로 보여 줍니다. 표 한 쪽에는 같은 날 경기만 올리고, 다 안 들어가면 카드가 돌아올 때마다 다음 쪽을 보여 줍니다. 진행 중인 경기가 있으면 경기 카드가 자리를 지키고, 누르면 15초 동안 다른 카드를 보여 준 뒤 돌아옵니다.
- **PC**: GPU, VRAM, CPU, RAM 사용량과 ComfyUI 대기열 개수입니다. PC가 꺼져 있으면 나오지 않습니다.
- **뉴스**: 제목과 언론사, 올라온 지 얼마나 됐는지만 보여 줍니다. 본문은 열지 않습니다.

| 종목 | 보여 주는 경기 |
|---|---|
| 축구 | 레알 마드리드(라리가, 챔피언스리그), 프리미어리그 전 경기 |
| 야구 | 애틀랜타 브레이브스 |
| NBA | 토·일·공휴일에 한국 시간 오전 9시부터 오후 1시 전에 시작하는 경기 |

진행 중인 경기, 24시간 안에 시작하는 경기, 시작한 지 12시간이 안 된 끝난 경기만 올립니다.

### 계속 켜 두기 위한 것
- **완전한 검정 바탕**에 글자와 빨간 줄 하나, 어두운 줄무늬만 놓습니다.
- **밤 모드**: 기본 0시부터 7시까지 밝기를 4%로 내리고 글자를 빨강으로 바꾸며 뉴스를 쉽니다.
- **화면 옮기기**: 1분마다 화면 전체를 조금씩 옮겨 같은 화소가 계속 켜져 있지 않게 합니다.
- **낮 밝기**: 폰 설정과 따로 40%, 70%로 낮춰 둘 수 있습니다.
- **오래된 값은 내립니다**: 20분 넘게 새로 받지 못한 점수, 2시간 넘은 날씨, 6시간 넘은 뉴스는 화면에서 지웁니다.

화면을 길게 누르면 설정이 열립니다. 짧게 누르면 6초 동안 오른쪽 아래에 **설정**이 나옵니다.

### 앱 안에서 업데이트
하루에 한 번 새 릴리스가 있는지 확인하고, 있으면 화면 아래에 한 줄로 알립니다. 설정에서 직접 확인할 수도 있습니다. 처음 한 번은 상황판에도 "알 수 없는 앱 설치"를 허용해야 합니다.

설치 전에 다음을 확인하고, 하나라도 다르면 설치하지 않습니다.

- 파일 크기와 SHA-256이 GitHub 릴리스에 적힌 값과 같은지
- 지금 설치된 앱과 같은 키로 서명됐는지
- 지금보다 새 버전인지

### 저장과 인터넷
설정은 폰 안에만 저장됩니다. 계정도 서버도 없고, 안드로이드 백업에도 넣지 않습니다. 인터넷은 아래 주소에서 값을 읽을 때만 씁니다.

| 값 | 읽는 곳 |
|---|---|
| 일정, 할 일 | 설정에 넣은 iCal 주소 |
| 날씨 | [Open-Meteo](https://open-meteo.com/) |
| 경기 | ESPN 공개 점수판 |
| 공휴일 | [Nager.Date](https://date.nager.at/) |
| 뉴스 | 설정에 넣은 RSS 주소 |
| PC 상태 | 설정에 넣은 PC 주소 (같은 공유기 안) |
| 업데이트 | 이 레포의 GitHub 릴리스 |

## PC 상태 프로그램

`pc-agent/agent.py`는 윈도우 PC의 CPU, 메모리, GPU 사용률, VRAM, ComfyUI 대기열 개수를 알려 줍니다. 파이썬만 있으면 되고 따로 설치할 것은 없습니다.

```
python pc-agent\agent.py
```

- 폰과 PC가 같은 공유기에 붙어 있어야 합니다. 공유기가 다르면 둘 다 Tailscale에 넣고 PC의 Tailscale 주소를 씁니다.
- 윈도우 방화벽에서 8765 포트로 들어오는 연결을 허용해야 폰에서 보입니다.
- 읽기만 합니다. 나가는 값은 사용률 숫자와 대기열 개수뿐이고, 파일 이름이나 생성 결과물은 보내지 않습니다.
- 암호 없이 같은 망의 누구에게나 이 숫자를 보여 줍니다. 공용 망에서는 켜 두지 마세요.

## 직접 빌드하기

Android Studio와 Android SDK 37.2가 필요합니다.

```bash
git clone https://github.com/HPotty36/deskboard.git
cd deskboard
./gradlew testDebugUnitTest assembleDebug
```

디버그 빌드는 `dev.deskboard.debug`로 따로 깔립니다. 업데이트 확인은 릴리스 빌드에서만 동작합니다.

<details>
<summary><b>프로젝트 구조</b></summary>

<br>

```
app/src/main/java/dev/deskboard/
  BoardModel.kt       값을 받아 오는 주기와 오래된 값 내리기
  Deck.kt             카드가 도는 순서와 머무는 시간
  Store.kt            설정 저장, 주소 검사
  data/Ics.kt         iCal 읽기와 반복 일정 펴기
  data/Scores.kt      점수판 읽기, 어떤 경기를 올릴지
  data/Names.kt       팀 이름 줄임말
  data/               날씨, 공휴일, 뉴스, PC 상태
  ui/BoardScreen.kt   시계와 일정 표, 밤 모드, 화면 옮기기
  ui/Cards.kt         경기, PC, 뉴스 카드
  ui/SettingsScreen.kt
  update/             새 버전 확인, 검사, 설치
app/src/test/         iCal, 경기 규칙, 카드 순서, 설정, 업데이트 테스트
pc-agent/agent.py     PC 상태 프로그램
tools/                README 배너, 화면을 찍을 때 쓰는 가짜 일정
DESIGN.md             화면 규칙과 값의 출처
```

</details>

## 고지

개인 프로젝트입니다. 경기 데이터는 ESPN의 공개 점수판에서 읽는데, 공식으로 제공되는 API가 아니라서 예고 없이 바뀌거나 막힐 수 있습니다. 어느 리그나 구단과도 관계가 없습니다. 글꼴은 [프리텐다드](https://github.com/orioncactus/pretendard)와 [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono)이고 둘 다 SIL 오픈 폰트 라이선스를 따릅니다.

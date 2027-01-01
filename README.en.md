<div align="center">

<img alt="Deskboard: a spare phone as an always-on desk display" src="docs/assets/banner-en.png" width="100%">

<br>

**An always-on screen for the spare Android phone on your desk**<br>
Clock, weather and today's agenda stay put. Beside them, scores, PC load and news headlines take turns.

[![Release](https://img.shields.io/github/v/release/HPotty36/deskboard?style=flat-square&color=E63B24&label=release)](https://github.com/HPotty36/deskboard/releases/latest)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3A3A3A?style=flat-square&logo=android&logoColor=white)](#install)
[![Layout](https://img.shields.io/badge/layout-landscape%20%C2%B7%20portrait-62D98B?style=flat-square)](#the-screen)
[![Storage](https://img.shields.io/badge/storage-on%20device-7A7A7A?style=flat-square)](#storage-and-network)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-161616?style=flat-square&logo=kotlin&logoColor=white)](#build)

[**Get the APK**](https://github.com/HPotty36/deskboard/releases/latest) · [Install](#install) · [The screen](#the-screen) · [PC agent](#pc-agent) · [Design](DESIGN.md) · [Build](#build) · [한국어](README.md)

</div>

The app's interface is in Korean.

## Install

1. Download `deskboard-x.y.z.apk` from [Releases](https://github.com/HPotty36/deskboard/releases/latest) and open it.
2. Allow "install unknown apps" for your browser or file app when asked.
3. Open the app, tap **설정** (Settings) at the bottom right, and paste your calendar address.

Runs on Android 8.0 and later. Later versions update from inside the app.

| Field | What goes in |
|---|---|
| Google Calendar | Calendar web → Settings → pick a calendar → **Secret address in iCal format**. One per line |
| TickTick | ticktick.com → Settings → the address from **Calendar subscription** |
| PC address | IP of the PC running the [PC agent](#pc-agent). Leave empty to hide the PC card |
| Weather | Place name, latitude, longitude. Defaults to Seoul |
| News | `name\|RSS address`, one per line |

> [!WARNING]
> Anyone who has a secret calendar address can read that calendar. The app keeps these addresses on the phone only, accepts `https://` addresses only, and blocks screenshots of the settings screen.

## The screen

**Always visible:** clock, date, one line of weather, today's events and tasks. The screen is drawn like a departure board: times in a monospaced face, events and games one per row in a striped table. Landscape puts clock, date and weather left of a red rule, with the agenda table and one card on the right. Portrait stacks clock, red rule, agenda table, card.

**The card** cycles through scores, PC and news, skipping whatever has nothing to show. Tap it to move on.

- **Scores**: one game shows a large score; several show a table with one game per row: time, teams, league. A page holds one day's games, and the next page shows the next time the card comes round. A live game keeps the card pinned.
- **PC**: GPU, VRAM, CPU, RAM and the ComfyUI queue length. Hidden while the PC is off.
- **News**: headline, outlet and age. No article text.

| Sport | Games shown |
|---|---|
| Football | Real Madrid (La Liga, Champions League), every Premier League game |
| Baseball | Atlanta Braves |
| NBA | Games starting 9:00–13:00 Korea time on weekends and Korean public holidays |

**Built to stay on:** pure black background, a night mode (midnight to 7 by default) that drops brightness to 4% and turns the text red, a small shift of the whole screen every minute against burn-in, and stale values are removed instead of lingering.

Long-press anywhere to open settings.

### Storage and network
Settings stay on the phone. There is no account and no server. The app reads from the iCal and RSS addresses you enter, [Open-Meteo](https://open-meteo.com/), ESPN's public scoreboard, [Nager.Date](https://date.nager.at/), your PC on the local network, and this repo's GitHub releases.

Before installing an update the app checks the file's size and SHA-256 against the release, that it is signed with the same key, and that it is newer.

## PC agent

`pc-agent/agent.py` reports CPU, memory, GPU load, VRAM and the ComfyUI queue length of a Windows PC. It needs Python and nothing else.

```
python pc-agent\agent.py
```

- Phone and PC must be on the same router, or both on Tailscale.
- Allow inbound connections on port 8765 in Windows Firewall.
- It is read-only and sends numbers only: no file names, no generated output.
- It has no password. Do not run it on a public network.

## Build

Needs Android Studio and Android SDK 37.2.

```bash
git clone https://github.com/HPotty36/deskboard.git
cd deskboard
./gradlew testDebugUnitTest assembleDebug
```

## Notes

A personal project. Scores come from ESPN's public scoreboard, which is not an official API and may change or stop without notice. Not affiliated with any league or club. The typefaces are [Pretendard](https://github.com/orioncactus/pretendard) and [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono), both under the SIL Open Font License.

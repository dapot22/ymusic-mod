# Yandex Music for Minecraft

**[Скачать YMusic 0.11.0 / Download JAR](https://github.com/dapot22/ymusic-mod/releases/download/v0.11.0/ymusic-0.11.0.jar)** · Fabric 26.3 · Java 25 · [Сборка / Build](BUILD.txt)

[English](#english) | [Русский](#русский)

---

## English

**0.11.0** — Press Y → Ещё for the queue, fullscreen player, HUD editor, listening rooms, local statistics and world music. [Guide in Russian](GUIDE.md). In-game testing is pending.

A client-side mod for **Minecraft Java 26.3 (Fabric)** that adds a Yandex Music player right inside the game. Press a hotkey, search for a track, click it, and the music plays while you build, mine or fight.

> **Status:** early version, work in progress. This mod is not affiliated with or endorsed by Yandex.

### Features

**0.10.0** adds six moods in My Wave using themed Yandex playlists. Choose a mood with the arrows and start the mix. Select My Wave to restore personalized recommendations.

Replace the old JAR manually once. Starting with 0.10.0, standard installations in `mods` check GitHub Releases on startup and every six hours. The mod checks the asset SHA-256 and Fabric dependencies, backs up the old JAR in `config/ymusic-updates` and replaces it after exit. The filename stays the same. Disable automatic updates under My Wave → Sound. For rollback, close the game, replace the installed file with the backup and remove the .bak suffix.

**0.9.0** — Click an artist's name below a track or in the bottom player to browse tracks and albums. On collaborations, each artist has a separate link. Select an album to see its tracks, or load more results at the end of the list.

- Search, My Wave, likes, playlists and 100 recently played tracks.
- Three-band EQ, cover colors, playback controls and an in-game HUD.
- Karaoke with LRCLIB lyrics and optional shared lyrics in Together mode. Lyrics requests send the title and artist to LRCLIB. Timing is estimated for plain lyrics.
- Optional Plasmo Voice audio mixing. Off by default. Normal voice activation applies.

### Requirements

- Minecraft Java **26.3**, Fabric Loader 0.19.5 or newer
- Fabric API 0.161.0+26.3 or newer
- Java 25
- A Yandex account with a **Plus** subscription and your OAuth token

### Installation

1. Download the JAR linked above.
2. Put the file into your `mods` folder.
3. Launch the game once and close it: the file `config/ymusic.json` will appear.
4. Put your token into the `token` field of that file and launch the game again.
5. Press **Y**, type a track name and click "Найти" (Search).

#### Token

Yandex does not provide an official way to get a token. The community has described several methods, for example in the [yandex-music-token](https://github.com/MarshalX/yandex-music-token) project. The token gives access to your account: keep it secret, never commit it to a public repository and never share it. It is stored in plain text in `config/ymusic.json`.

### Building from source

Use JDK 25. Place the Plasmo Voice client JAR at `libs/plasmovoice-fabric-26.3-2.2.0-beta.4.jar` before compiling.

```
./gradlew build
```

The finished mod appears in `build/libs/`. The file with `sources` in its name is not needed.



### Good to know

- The mod uses the **unofficial** Yandex Music API. It may stop working at any moment if Yandex changes something.
- Using the token outside Yandex's own apps may violate the service's terms. The mod is intended for personal use only.
- The mod does not download or store music, it only streams it.

---

## Русский

**0.11.0** — Нажми Y → Ещё для доступа к очереди, полноэкранному плееру, редактору HUD, комнатам, статистике и музыке мира. [Инструкция](GUIDE.md). В игре версия пока не проверена.

Клиентский мод для **Minecraft Java 26.3 (Fabric)**: плеер Яндекс Музыки прямо в игре. Нажимаешь горячую клавишу, ищешь трек, кликаешь, и музыка играет, пока ты строишь, копаешь или воюешь.

> **Статус:** ранняя версия, проект в разработке. Мод не связан с Яндексом и не одобрен им.

### Возможности

**Версия 0.10.0** добавляет шесть настроений. Открой «Мою волну», выбери настроение стрелками и нажми «Включить подборку». Мод подбирает тематические плейлисты Яндекса. Чтобы вернуться к персональным рекомендациям, выбери «Моя волна».

Замени старый JAR вручную один раз. С версии 0.10.0 при обычной установке в `mods` мод проверяет GitHub Releases при запуске и каждые шесть часов. Он сверяет SHA-256 и зависимости Fabric, сохраняет резервную копию в `config/ymusic-updates` и заменяет JAR после выхода из игры. Имя файла остаётся прежним. Выключить автообновление можно в «Моя волна» → «Звук». Для отката закрой игру, замени установленный JAR резервной копией и убери расширение .bak.

**Версия 0.9.0** — нажми на имя исполнителя под треком или в нижней панели плеера. В карточке можно переключаться между треками и альбомами, открыть альбом и загрузить следующую страницу. У совместных песен каждое имя открывает отдельную карточку.

- Поиск, «Моя волна», лайки, плейлисты и история последних 100 прослушиваний.
- Трёхполосный эквалайзер, цвета обложки и управление музыкой в игре.
- Караоке и синхронизация через «Вместе». Для поиска текста мод отправляет название песни и исполнителя в LRCLIB. Без временных меток синхронизация приблизительная.
- Передача музыки через Plasmo Voice по умолчанию выключена. Действуют обычные настройки активации микрофона.

### Требования

- Minecraft Java **26.3**, Fabric Loader 0.19.5 или новее
- Fabric API 0.161.0+26.3 или новее
- Java 25
- Аккаунт Яндекса с подпиской **Плюс** и ваш OAuth-токен

### Установка

1. Скачай JAR по ссылке в начале страницы.
2. Положи файл в папку `mods`.
3. Запусти игру один раз и закрой: появится файл `config/ymusic.json`.
4. Впиши свой токен в поле `token` этого файла и запусти игру снова.
5. Нажми **Y**, введи название трека и нажми «Найти».

#### Токен

Официального способа получить токен у Яндекса нет. Сообщество описало несколько способов, например, в проекте [yandex-music-token](https://github.com/MarshalX/yandex-music-token). Токен даёт доступ к аккаунту: храни его в секрете, не выкладывай в публичные репозитории и не отправляй другим людям. Он хранится в `config/ymusic.json` открытым текстом.

### Сборка из исходников

Для сборки нужны JDK 25 и клиентский JAR Plasmo Voice в `libs/plasmovoice-fabric-26.3-2.2.0-beta.4.jar`.

```
./gradlew build
```

Готовый мод появится в `build/libs/`. Файл со словом `sources` в названии не нужен.



### Важно знать

- Мод использует **неофициальный API** Яндекс Музыки. Он может перестать работать в любой момент, если Яндекс что-то изменит.
- Использование токена вне приложений Яндекса может нарушать условия сервиса. Мод задуман только для личного использования.
- Мод не скачивает и не сохраняет музыку, а только воспроизводит её потоком.

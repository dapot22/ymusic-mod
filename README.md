# Yandex Music for Minecraft

[English](#english) | [Русский](#русский)

---

## English

A client-side mod for **Minecraft Java 26.3 (Fabric)** that adds a Yandex Music player right inside the game. Press a hotkey, search for a track, click it, and the music plays while you build, mine or fight.

> **Status:** early version, work in progress. This mod is not affiliated with or endorsed by Yandex.

### Features

- Player screen opened with a hotkey (**Y** by default, rebindable in the controls menu)
- Track search with a paginated results list
- Track covers in the list and in the player
- Queue with "Previous" and "Next" buttons and automatic switching to the next track
- Pause, stop, volume control, progress bar with elapsed time
- Audio goes through OpenAL, the same sound engine the game itself uses
- Client-side only: no need to install it on a server

### Requirements

- Minecraft Java **26.3**, Fabric Loader 0.19.5 or newer
- Fabric API 0.161.0+26.3 or newer
- Java 25
- A Yandex account with a **Plus** subscription and your OAuth token

### Installation

1. Download `ymusic-*.jar` (from Releases or from the build artifacts in the Actions tab).
2. Put the file into your `mods` folder.
3. Launch the game once and close it: the file `config/ymusic.json` will appear.
4. Put your token into the `token` field of that file and launch the game again.
5. Press **Y**, type a track name and click "Найти" (Search).

#### Token

Yandex does not provide an official way to get a token. The community has described several methods, for example in the [yandex-music-token](https://github.com/MarshalX/yandex-music-token) project. The token gives access to your account: keep it secret, never commit it to a public repository and never share it. It is stored in plain text in `config/ymusic.json`.

### Building from source

You need JDK 25 and Gradle 9.5+:

```
gradle build
```

The finished mod appears in `build/libs/`. The file with `sources` in its name is not needed.

The repository already contains a GitHub Actions setup: a build starts automatically on every change, and the finished jar can be downloaded from the run's artifacts.

### Good to know

- The mod uses the **unofficial** Yandex Music API. It may stop working at any moment if Yandex changes something.
- Using the token outside Yandex's own apps may violate the service's terms. The mod is intended for personal use only.
- The mod does not download or store music, it only streams it.

### Roadmap

- Playlists and the "Liked tracks" section
- Ducking Minecraft's vanilla music
- Seeking by clicking the progress bar

---

## Русский

Клиентский мод для **Minecraft Java 26.3 (Fabric)**: плеер Яндекс Музыки прямо в игре. Нажимаешь горячую клавишу, ищешь трек, кликаешь, и музыка играет, пока ты строишь, копаешь или воюешь.

> **Статус:** ранняя версия, проект в разработке. Мод не связан с Яндексом и не одобрен им.

### Возможности

- Окно плеера по горячей клавише (по умолчанию **Y**, меняется в настройках управления)
- Поиск треков с постраничным списком результатов
- Обложки треков в списке и в плеере
- Очередь: кнопки «Назад» и «Дальше», автоматический переход к следующему треку
- Пауза, стоп, регулировка громкости, полоса прогресса со временем
- Звук идёт через OpenAL, то есть через тот же звуковой движок, что и сама игра
- Только клиентская часть: на сервере мод не нужен

### Требования

- Minecraft Java **26.3**, Fabric Loader 0.19.5 или новее
- Fabric API 0.161.0+26.3 или новее
- Java 25
- Аккаунт Яндекса с подпиской **Плюс** и ваш OAuth-токен

### Установка

1. Скачай `ymusic-*.jar` (из раздела Releases или из артефактов сборки во вкладке Actions).
2. Положи файл в папку `mods`.
3. Запусти игру один раз и закрой: появится файл `config/ymusic.json`.
4. Впиши свой токен в поле `token` этого файла и запусти игру снова.
5. Нажми **Y**, введи название трека и нажми «Найти».

#### Токен

Официального способа получить токен у Яндекса нет. Сообщество описало несколько способов, например, в проекте [yandex-music-token](https://github.com/MarshalX/yandex-music-token). Токен даёт доступ к аккаунту: храни его в секрете, не выкладывай в публичные репозитории и не отправляй другим людям. Он хранится в `config/ymusic.json` открытым текстом.

### Сборка из исходников

Нужны JDK 25 и Gradle 9.5+:

```
gradle build
```

Готовый мод появится в `build/libs/`. Файл со словом `sources` в названии не нужен.

Репозиторий уже содержит настройку GitHub Actions: при каждом изменении сборка запускается автоматически, а готовый jar можно скачать из артефактов запуска.

### Важно знать

- Мод использует **неофициальный API** Яндекс Музыки. Он может перестать работать в любой момент, если Яндекс что-то изменит.
- Использование токена вне приложений Яндекса может нарушать условия сервиса. Мод задуман только для личного использования.
- Мод не скачивает и не сохраняет музыку, а только воспроизводит её потоком.

### Планы

- Плейлисты и раздел «Мне нравится»
- Приглушение ванильной музыки Minecraft
- Перемотка по клику на полосу прогресса

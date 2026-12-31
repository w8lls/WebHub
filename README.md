<div align="center">
  <img src="docs/banner.png" width="100%" alt="WebHub">
  <p><strong>Браузер, планшет и общие экраны для Minecraft</strong></p>
  <p>
    <a href="https://github.com/swagga22/WebHub/releases/tag/v26.1.2-beta-1"><img alt="Beta 1" src="https://img.shields.io/badge/beta-1-7954e8?style=flat-square"></a>
    <img alt="Minecraft 26.1.2" src="https://img.shields.io/badge/Minecraft-26.1.2-529348?style=flat-square">
    <img alt="Fabric" src="https://img.shields.io/badge/loader-Fabric-c1a576?style=flat-square">
    <img alt="Java 25" src="https://img.shields.io/badge/Java-25-e87638?style=flat-square">
    <img alt="Windows x64" src="https://img.shields.io/badge/client-Windows_x64-1679cf?style=flat-square">
  </p>
  <p>
    <a href="https://github.com/swagga22/WebHub/releases/download/v26.1.2-beta-1/webhub-26.1.2-beta-1.jar"><strong>Скачать JAR</strong></a> ·
    <a href="docs/guide.md">Руководство</a> ·
    <a href="docs/building.md">Сборка</a> ·
    <a href="https://github.com/swagga22/WebHub/issues/new/choose">Сообщить об ошибке</a> ·
    <a href="docs/english.md">English</a>
  </p>
</div>

Соберите в мире "кинотеатр" из блоков, включите ролик и нажмите **«Синхронизировать для всех»**. Зрители смогут смотреть вместе, а громкость каждый может настроить у себя. Для короткого видео достаньте планшет и поверните его к друзьям. Для личных вкладок нажмите <kbd>B</kbd>.

## Установка

1. Установите [Fabric Loader](https://fabricmc.net/use/installer/) 0.20.1 или новее и [Fabric API](https://modrinth.com/mod/fabric-api/versions?g=26.1.2) для Minecraft 26.1.2. Нужна Java 25.
2. Скачайте [WebHub Beta 1](https://github.com/swagga22/WebHub/releases/tag/v26.1.2-beta-1). Положите один и тот же файл `webhub-26.1.2-beta-1.jar` в папку `mods` клиента и сервера. Уберите предыдущую версию WebHub и отдельный MCEF.
3. Запустите игру на Windows x64. При первом запуске дождитесь распаковки встроенного Chromium. Перед обновлением существующего мира сделайте резервную копию.

> [!IMPORTANT]
> Планшет по умолчанию показывает поддерживаемое публичное видео ближайшим игрокам. Клавиша V меняет только положение корпуса и превью. Для личного просмотра используйте B или заранее выключите «Публичное видео и звук» в настройках планшета.

## Управление

| Действие | Как выполнить |
| --- | --- |
| Открыть браузер в мире или главном меню | <kbd>B</kbd> |
| Включить планшет или открыть его окно | ПКМ с планшетом в руке |
| Ввести адрес на планшете или экране | <kbd>Shift</kbd> + ПКМ |
| Повернуть планшет и вернуть обратно | <kbd>V</kbd> |
| Синхронизировать ролик | ПКМ конфигуратором → «Синхронизировать для всех» |
| Указать на экран | <kbd>R</kbd> с конфигуратором или лазером |
| Открыть настройки WebHub | <kbd>Ю</kbd> на русской раскладке |

## Сервер

По умолчанию OP управляет экранами. Остальные игроки видят и слышат видео. С [LuckPerms](https://luckperms.net/) можно выдать управление отдельной группе, например `cinema`.

```text
/lp group cinema permission set webhub.screen.manage true
```

Каждый клиент сам загружает видео. Сервер синхронизирует адрес, позицию, паузу и разворот плеера внутри экрана. Реклама, буферизация и региональные ограничения могут влиять на воспроизведение. [Подробнее о группах экранов, звуке и дальности загрузки](docs/guide.md).

## Перед первым просмотром

Используйте публичные ролики без входа. На общих экранах адрес и ввод передаются другим участникам. Не вводите пароли и не открывайте ссылки с токенами. Мод блокирует веб-контент, если проверка песочницы Chromium не проходит. Это предварительная сборка без цифровой подписи разработчика.

<details>
<summary>WebHub в Mod Menu</summary>

![Карточка WebHub Beta 1 в Minecraft](docs/mod-menu.png)

</details>

## Автор и лицензии

**svvagga** · [GitHub](https://github.com/swagga22) · [Telegram](https://t.me/dk_swag_ga)

[MIT](LICENSE) распространяется на собственный код и оригинальные ресурсы WebHub. В проекте использованы работы авторов WebDisplays, MCEF, JCEF, Chromium и других компонентов. Их условия приведены в [NOTICE](NOTICE-WebHub.txt) и [лицензиях компонентов](main/resources/licenses).

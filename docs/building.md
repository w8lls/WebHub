# Сборка WebHub Beta 1

## Нативный комплект

Самый простой вариант — скачать [полный архив исходников](https://github.com/swagga22/WebHub/releases/download/v26.1.2-beta-1/webhub-26.1.2-beta-1-src.zip). Он включает проверенный комплект CEF. Перейдите к разделу «Сборка JAR».

Если вы клонировали репозиторий или взяли стандартный архив GitHub, скачайте [JAR Beta 1](https://github.com/swagga22/WebHub/releases/download/v26.1.2-beta-1/webhub-26.1.2-beta-1.jar). В корне проекта выполните команду с Python 3.12. Скрипт извлечёт только нативный комплект и проверит SHA-256 без запуска JAR.

```powershell
python tools/restore_runtime.py "$env:USERPROFILE/Downloads/webhub-26.1.2-beta-1.jar"
```

## Сборка JAR

Откройте корневой проект WebHub как Gradle-проект. Используется Gradle 9.5.1 с JDK 25 в PATH. На Windows сборка читает уже загруженные файлы ModrinthApp из %APPDATA%/ModrinthApp, версию 26.1.2-0.20.1 и Fabric API из profiles/Fabric 26.1.2/mods. Пути можно переопределить свойствами `-PlauncherHome` и `-PmodsDir`. Нужны аннотации JetBrains в кэше Gradle и два файла API для компиляции интеграций, cc-tweaked.jar и vivecraft.jar. Укажите каталог этих файлов через `-PoptionalApis` либо положите их в libs. Игрокам устанавливать эти интеграции не требуется.

```powershell
gradle --offline -PoptionalApis=C:/path/to/apis jar
```

Результат находится в `build/libs`. Widen.java подготавливает сигнатуры только для javac. В JAR они не входят. В игре используется webhub.accesswidener. Готовые текстуры включены в проект. Классы Apache для распаковки находятся в libs/cef-runtime.jar. Проверьте наличие файла `native/windows_amd64.tar.gz`. SHA-256 пакета в этой сборке `16e70884f2c690f5dd7daf035d080fbbe986a06b68f8e99cf77e065ef60e6035`. Уведомления об авторстве и лицензиях сохранены в main/resources/NOTICE-WebHub.txt и сопутствующих LICENSE.

## Авторство

MIT распространяется на собственный код и оригинальные ресурсы WebHub by svvagga. Условия для остальных компонентов приведены в NOTICE-WebHub.txt и main/resources/licenses. Распространяйте архив исходников вместе с JAR для возможности пересборки MCEF.

## Нативный хост

WebHub использует Chromium 158.0.8127.89 из CEF 158.0.6+g23f1736. Мод запускает официальный bootstrap.exe под именем webhub.exe. Его клиентская библиотека webhub.dll передаёт объект песочницы в обе функции CEF. Старые DLL JCEF и jcef_helper.exe не требуются. Классы org.cef сохранены для совместимости Java API. На стороне Java нет резервного запуска Chromium. Распакованный каталог содержит LICENSE.txt и CREDITS.html из поставки CEF.

Хост и игра обмениваются двоичными сообщениями через два анонимных канала stdin/stdout. Дескрипторы не наследуются рендерерами. Доступа по сети к интерфейсу управления нет. Идентификаторы вкладок назначает сторона Java. Запросы со страниц идут через обработчик WebHub только из главного фрейма. В протоколе нет запуска команд ОС. Скрипты мода работают внутри V8 страницы. Неподдерживаемые схемы, всплывающие окна и старый файловый протокол webhub:// не открываются этим хостом. Не вводите секреты на общих экранах, их адреса и клавиатурный ввод синхронизируются между игроками.

Для обычной сборки JAR этот раздел можно пропустить. Для пересборки нативной части нужен [CEF Windows x64 minimal](https://cef-builds.spotifycdn.com/cef_binary_158.0.6%2Bg23f1736%2Bchromium-158.0.8127.89_windows64_minimal.tar.bz2) с SHA-1 2abb78fcd3b07ea0fb2014e3867a0902f19f1731. Распакуйте подкаталоги include, libcef_dll, Release, Resources и остальные файлы этого комплекта в sdk. Требуются Python 3.12, Visual Studio 18 Community с MSVC x64 и Windows SDK. В чистом каталоге проекта выполните команды ниже, затем соберите JAR через Gradle. Для другой установки VS скорректируйте путь к vcvars64.bat. Перед публичным распространением проверьте подписи и подпишите нативные компоненты своим сертификатом. Это тестовая сборка без подписи разработчика WebHub.

```powershell
New-Item -ItemType Directory -Force obj, native
.\hostsrc\compile.cmd
python hostsrc/pack.py pack
```

[На главную](../README.md)

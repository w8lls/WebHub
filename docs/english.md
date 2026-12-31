# WebHub for Minecraft 26.1.2

[Download Beta 1](https://github.com/swagga22/WebHub/releases/tag/v26.1.2-beta-1) · [Русский](../README.md)

WebHub brings shared video screens, a handheld tablet and a personal Chromium browser into Minecraft. The client runs on Windows x64.

## Install

1. Use Java 25, [Fabric Loader](https://fabricmc.net/use/installer/) 0.20.1 or later and [Fabric API](https://modrinth.com/mod/fabric-api/versions?g=26.1.2) for Minecraft 26.1.2.
2. Install the same WebHub JAR on every client and the server. Remove older WebHub builds and standalone MCEF. Back up existing worlds before upgrading.
3. Allow the embedded runtime to unpack on first launch. Web content stays disabled if the Chromium sandbox check fails.

## Watch together

- **Shared screens**. Right-click a screen to activate it. Shift + right-click opens the address field. Use the screen configurator to sync playback. The server coordinates the timeline, while viewers load media individually. Website restrictions and ads can affect playback.
- **Tablet**. Right-click to power on. Supported public videos are shared by default. Press V to turn the tablet around and toggle your preview. To stop sharing, disable public video and audio in the tablet settings or power off.
- **Personal browser**. Press B in game or on the title screen. Its tabs are separate from the tablet.

By default, only server operators can control shared screens. Grant the LuckPerms permission `webhub.screen.manage` to allow a group to manage them.

Use public videos without signing in. Shared screen URLs and input are sent to other clients. Keep passwords and private links out of WebHub. This is an unsigned preview build.

## Credits

Created by [svvagga](https://github.com/swagga22). Original WebHub code and assets are covered by the [MIT license](../LICENSE). See [third-party notices](../NOTICE-WebHub.txt) and [component licenses](../main/resources/licenses).

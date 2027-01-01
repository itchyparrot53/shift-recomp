# Installing

## Get the app

1. On your device, open the [newest release](https://github.com/itchyparrot53/shift-recomp/releases/latest) and download `Shift.apk`. You can also copy it over from a computer.
2. Open the file. The first time, Android says it can't install apps from there. Press **Settings**, switch on **Allow from this source**, and go back.
3. Press **Install**. If Play Protect doesn't recognise the app, press **More details**, then **Install anyway**.

## Get your files ready

You need two files, both **your own**:

- **Your disc image:** an `.iso` made from your *Need for Speed: Shift* disc. It has to be the European (PAL) one.
- **Title update 3** (version 0.0.3.3): a 3.9 MB file from your console, with a name that starts with `TU_`.

The app checks both and tells you if one is a different version.

Copy them to **Downloads** or to your SD card. If they're in a `.zip` or `.7z`, unpack them first. We can't help you find game files, so please don't ask.

## Set it up

1. Open the app and press **Set up the game**.
2. Press **Find it for me**. Android shows a page called **All files access**. Switch it on and go back. The app looks for your `.iso` and asks if it found the right one.
   You can also press **Choose the file myself**, which doesn't need any access.
3. If the app didn't find the title update as well, choose it.
4. Press **Build the game**. This takes about 5 minutes on an AYN Thor. Your device will get warm, and you can use it for other things while it builds.
5. Press any button on your controller to check that it works.
6. Press **Play**.

Leave the `.iso` where it is, because the game plays from it.

## Update

Install the new version over the old one. Your saves and settings stay. Sometimes the app asks you to build the game again, which takes as long as the first time.

**Uninstalling deletes your saves**, so never uninstall to update. To be safe, make a [backup](guide.md#saves) first.

## If something goes wrong

| What you see | What to do |
|---|---|
| "App not installed" | You have a version with a different signature, such as one you built yourself. Android can't update from one to the other. |
| No disc image found | Check that it's unpacked and ends in `.iso`. Some apps keep files where others can't see them, so move it to Downloads. |
| The app can't read your file any more | **All files access** is off. Turn it on again, or choose the file yourself. |
| Your disc is a different release | Only the European (PAL) disc works. |
| It's the wrong title update | Only title update 3 works. Older ones don't. |
| The build stops | Press **Continue building**. If it stops again, close other apps, because it needs memory. |
| It stays on **Loading** or a black screen after you change **Detail** | Wait. The game is getting its graphics ready, which takes a minute or two and only happens once. |
| The picture turns white in a race | Open **Settings**, then **Graphics driver**, and choose the recommended Turnip driver. |
| The picture flickers, shows blocks of colour or stays black | Try another **Graphics driver**, then **Draw straight to memory** on the same page. |
| It's slow or too hot | Choose **Low** under **Quality**. If it's still too hot, set **Frame rate limit** to 25 or 20. If you raised the limit to 40 or 60, put it back to 30 first. |
| Something looks wrong at the sides of a long screen | Switch off **Widescreen** in **Settings**, then tell us about it. |
| Wrong colours or missing things | In **Settings**, switch off **Fast graphics**. If that doesn't help, try another **Graphics driver** on the same page. |

Still stuck? Press **Game logs** on the main screen, then **Support pack**, and choose **Save to Downloads**. Then [open an issue](https://github.com/itchyparrot53/shift-recomp/issues/new/choose) and add the zip. Issues are public, and the zip includes the name and location of your disc image. [What's in it](guide.md#support-pack)

Would you rather ask someone? Press **Discord** on the main screen to join us. The help channel opens first.

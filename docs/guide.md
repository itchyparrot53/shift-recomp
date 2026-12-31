# User guide

New here? Start with [Installing](install.md).

## Controls

| | |
|---|---|
| Right trigger | Throttle |
| Left trigger | Brake |
| Left stick | Steer |
| Start | Pause |

The game lists the other buttons under **Options**. It always shows Xbox buttons, whatever your controller has on it.

### Without a controller

Choose **Use on-screen controls** in the last step of the setup, or press **Controls** on the main screen.

- **Steer** with your left thumb. The stick appears wherever you touch on the left.
- **Hold two buttons with one thumb** by sliding from one to the other. Slide from Throttle to A and the throttle stays on.
- **Look around** by dragging an empty part of the screen on the right.
- **Move, resize or hide** any button. In the game, open **Menu**, then **Sound and controls**, then **Arrange controls**.

The buttons hide while you're using a controller. Touch the screen to bring them back.

## The menu in the game

Press **Back**, or **Select** and **Start** together. With touch, press **Menu** in the corner. If you can't see it, touch the screen first.

The race pauses while the menu is open. You can change the picture, volume, vibration, controls and cheats there, and exit the game. Most changes show straight away. For the others, the menu tells you and offers **Restart the game**.

## Settings

Changes you make on the main screen take effect the next time you start the game. You can change many of them from the menu while you play.

| Setting | What it does |
|---|---|
| Quality | Low, Medium, High or Best. Sets the others for you, except the frame rate limit and colours. |
| Frame rate limit | 20, 25, 30, 40 or 60. The console ran the game at 30, and that's what you start with. Above it everything moves more smoothly, but the device gets warmer and the battery runs down sooner. |
| Extra speed | Some draws the mirrors, reflections and gauges less often, which you'll hardly notice. More also leaves out the blur at speed and softens the shadows. Most also makes the picture a little softer, if Detail is 1. Takes effect the next time you start the game. |
| Detail | Draws 1, 2 or 4 times as many pixels as the console. 2 and 4 look much better but run slower. After a change, the next start takes a minute or two longer. |
| Cleaner edges | Sharpens edges as the picture is enlarged, instead of just stretching it. It makes almost no difference to speed. |
| Vivid colours | A little more contrast and colour than on the console. |
| Smooth edges | Softens jagged lines. Runs slightly slower. |
| Console edge smoothing | Finer than Smooth edges, but it runs slow and hot on a handheld. |
| Show frame rate | A small counter at the top of the screen. |
| Save memory | Clears graphics the game hasn't used for a while. Leave it on unless you have memory to spare. |
| Fast graphics | Leave it on. Only switch it off if something in the picture looks wrong. |
| Animated main screen | Smoke, lights and a little rain behind the menu. It stops when the game starts. |
| Menu clicks | A quiet click as you move around the app. It's silent when your device is muted. |

**Too hot?** Choose **Low** first, then set **Frame rate limit** to 25 or 20.

### Quality

| Quality | Detail | Smooth edges | Extra speed | On an AYN Thor |
|---|---|---|---|---|
| Low | 1 | Off | Most | 60 frames per second, with the limit at 60 |
| Medium | 1 | On | More | 30 in version 0.1.0 |
| High | 2 | On | Some | About 27 in version 0.1.0 |
| Best | 4 | On | Off | About 15 in version 0.1.0 |

Version 0.1.0 never went above 30 and had no Extra speed. We haven't measured Medium, High and Best again since.

**Want 60?** Choose **Low**, then set **Frame rate limit** to 60. If your device can't hold it or gets too hot, try 40.

### Speed test

1. Start any event and get out on the track.
2. Open the menu in the game and choose **Speed test**, then **Start**.
3. Drive as you normally would for 25 seconds.

It tells you how fast the game ran. Test the other qualities the same way to compare them.

## Graphics driver

The driver is the software that runs your device's graphics chip. On an AYN Thor, races turned white with the built-in driver and looked right with a Turnip one. The app offers to download the recommended driver before you play, StevenMXZ Turnip v27.0.0-R2. Other chips may need another one, so see [which one to try](../README.md#which-graphics-driver).

To choose one yourself, open **Settings** and press the button under **Graphics driver**. You can download a Turnip driver with one press, or add one from a `.zip` file. The app gets it from its maker's page. If the game doesn't start with it, go back to **Built-in driver**.

The app reads which chip you have and puts the driver to try first at the top. Only the one for the AYN Thor's chip has been tested by us.

**Draw straight to memory** is on the settings page, under the driver. Try **On** if the picture flickers, shows blocks of colour or stays black, or if the game closes by itself. It only works with a Turnip driver, and the device may get warmer. **Automatic** uses it on the Adreno 6xx and 8xx.

## Cheats

Press **Cheats** on the main screen, or open the menu in the game, and switch on what you want. Cheats take effect the next time you start the game, as long as it has a save. If you're new to the game, start a career first.

| Cheat | What you get | If you switch it off |
|---|---|---|
| Unlimited money | Your cash is topped up to $99,999,999 every time the game starts | You keep whatever is left |
| All car tiers | Tiers 1 to 5 | They stay in your save |
| Every car | All 71 cars in the game, in My Cars, with 99 garage spaces and Tiers 1 to 5 | They stay in your save |

The app copies your save each time it adds a cheat. **Undo the last cheat** puts that copy back, but you lose anything you've played since.

## Updates

Once a day, the app checks GitHub for a newer version and tells you if there is one. It sends nothing about you or your device, and it never installs anything by itself. You can switch this off, or press **Check now**, at the end of **Settings**.

## Support pack

Has something gone wrong? Press **Game logs** on the main screen, then **Support pack**, soon after it happens. It makes one zip file, which you can save to Downloads or share. To ask for help, press **Discord** on the main screen and post it there.

| What's in it | What's not in it |
|---|---|
| Your device, Android version, chip, memory and free space | Your disc, the title update or the built game |
| The app's settings, cheats and last speed test, and how long you've played | Your saves |
| Your graphics chip, and the driver the game used | |
| The logs from the last five times you played, and from building the game | Your accounts or any of your other files |
| How the game ended, and what Android recorded about it | |
| The name, location and size of your disc image, and whether the title update is there | |

The app never sends anything on its own. The zip is all plain text, so you can open it and read it first.

## Saves

The game saves automatically to the app's own folder: `Android/data/com.shift.recomp/files/shift/user`. Android hides that folder from most file apps, but you can copy it with a computer over USB.

Updating the app keeps your saves. **Uninstalling it deletes them.**

### Back up and restore

Press **Saves** on the main screen. If the game is running, exit it first.

- **Back up now** saves your progress to one small file, wherever you choose. The app reads it back to check it.
- **Restore a backup** checks the file, then replaces the saves on this device with it. It works on other devices too.
- **Undo the last restore** puts back the saves you had before it, in case you change your mind.

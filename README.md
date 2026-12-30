# Iris Reader

## What Iris Reader can do

**Reading**
- Reads EPUB and PDF. PDFs are reflowed into pages that fit your screen (or switch to the original pages).
- One column, page-flipping by default. Text is laid out to fit the display, like Liseur.
- Page-turn animations: realistic page curl (fold follows the corner you hold), slide, cover, fade, none.
- Pinch to change the font size. Swipe the left edge up or down to change brightness, and go below the minimum by dimming.
- Big chapter headings, chapters start on a new page, sentences that cross a page are kept whole.
- Pictures and covers inside books. PDF headings keep their large and bold look.
- Paper, linen and parchment page textures, reader themes, auto light and dark, justified text, tap zones, volume keys.

**Dictionary**
- Built-in dictionary for StarDict (.ifo/.idx/.dict) and MDict (.mdx/.mdd with css and js). Zip files are unpacked.
- Press and hold a word for the meaning in a floating window that stays clear of the sentence you are reading.
- Two dictionaries shown at once, or open other dictionary apps in a floating window.
- Meaning window: width, text size, theme, contrast and background; scroll and pinch inside it.
- Press-and-hold can instead show a menu: copy, share, web search, dictionary, whole sentence.
- Newly imported dictionaries become the first dictionary automatically.
- Settings > Dictionaries lists places to download dictionary files (FreeDict, FreeMdict forum, StarDict project).

**Words to review**
- Every looked-up word is saved with its meaning, the sentence and the book.
- Meanings shown in parts: word, pronunciation, part of speech, numbered senses, examples. Card or list view.
- Latest and most searched first. Review card on the home screen.
- Home-screen widget with adjustable text size and solid background; tap a word for the full entry.
- Notifications with a word and its meaning every few hours.

**Home and stats**
- Bookshelf with the last-read book highlighted, plus reading, to-read, finished and all counts.
- Motivation card with your streak in big type, weekly reading time, and a pet that is happy or sad depending on growth and consistency.
- Streak grid and reading-time chart you swipe between, daily or weekly.
- Badges for reading time, consistency and milestones (bronze, silver, gold, platinum). Locked badges show a lock; tap one to see how to earn it.
- More stats: best streak, daily average, best day, time per book.

**Your data**
- Backup of streaks, badges, stats, words and progress: Google Drive auto-backup, a hidden file in a folder you choose, or export and import.
- Choose your own accent colour. Light and dark follow the system. Light, small, no ads.


EPUB + PDF reader with a built-in dictionary (StarDict and MDict .mdx/.mdd + css/js), reading-streak stats with a pet, badges, word-review tab, home-screen widget and word notifications.

## Build and update (zip upload)
1. Create `.github/workflows/build.yml` in your repo (paste the contents of `build.yml`). Do this once.
2. Upload a project zip to the repo. The zip name doesn't matter (`Iris-Reader.zip`, `Iris-Reader-1.2.0.zip`, `Iris Reader (2).zip`...), and the project can be at the top of the zip or inside any folder.
3. The workflow unpacks it, replaces the old project files with the new ones, deletes the zip, commits that, and builds. Download `Iris-Reader-<version>-<code>.apk` from the run's Artifacts.

- `.github/` is never replaced by a zip, so edit the workflow in GitHub if you want to change it.
- Several zips at once: the most recently added is used, all are deleted.
- If a zip has no `settings.gradle(.kts)`, nothing is changed and the zip is kept; the run fails with a message.
- versionName: zip name (if it has a version like 1.2.0) > `version.properties`. versionCode = run number + 100, so each build installs over the previous one.
- Every build is signed with the same bundled key (`ci/pagewise-ci.jks`). To use your own, add repo secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`, and keep that key forever.
- Rebuild what is already in the repo: Actions tab > Build APK > Run workflow.

## Textures
Built-in: paper, linen, parchment (generated, no image files). You can also add your own texture images from Settings.

## Dictionaries
Settings → Dictionaries → Import. Pick all files of a dictionary together (e.g. .ifo + .idx + .dict.dz, or .mdx + .mdd + .css + .js) or a .zip. Choose a first and optional second dictionary; both show together in the floating panel.
Not supported: MDict v3, encrypted MDX.


## What changed in this version
- Text-reflow reader (like Liseur): EPUB/PDF text is extracted and paginated to fit your screen. Page curl, slide, cover, fade or none; pinch to change text size (remembered).
- Accent colour picker, automatic light/dark, vector icons everywhere, medal badges, 3D-style animated pets.
- Home: continue-reading card, big streak and weekly time, swipeable streak matrix / reading-time chart (daily or weekly), overview tiles.
- Meanings in Words, widget and notifications are cleaned from HTML. Widget has adjustable text size and a solid white/black background.
- Meaning window: width, height, pinch text scale, theme, contrast and background options.
- PDF files without selectable text fall back to original page images automatically.


## This update
- Reader: brightness by swiping up/down on the left edge (below the minimum it dims the screen), corner-aware page curl, images and covers inside books, bigger chapter headings with chapters starting on a new page, sentences that run across pages stay joined (PDF too).
- Meaning window: follows the chosen background, can be tapped, scrolled and pinched without closing.
- Press and hold: choose "Look up word" or "Selection menu" (copy, share, web search, dictionary, whole sentence) in Settings > Word lookup.
- Newly imported dictionaries become the first dictionary automatically.
- Words: meanings split into word, pronunciation, part of speech, numbered senses and examples, never truncated; Home has a "Words to review" card. Widget and notification taps open the full entry.
- Badges: locked badges show their dimmed icon with a lock; tap any badge for details.
- Backup (Settings > Backup and restore): Google Drive auto backup, a hidden file in a folder you pick, and manual export/import.

- Page turning now bends the page around a roll like Liseur's reader; the fold leans towards the corner you hold.
- PDF reflow: headings keep their big/bold look, running headers and page numbers are dropped, and pictures (including the cover) are carried over.
- Badges redrawn as metal medals (bronze, silver, gold, platinum) in three shapes.

## Licence
Iris Reader is free for noncommercial use under the [PolyForm Noncommercial License 1.0.0](https://polyformproject.org/licenses/noncommercial/1.0.0). You may use, copy, change and share it, but not sell it or use it to make money without permission. See the LICENSE file in the repository.

Third-party code and credits are listed in NOTICE.md.

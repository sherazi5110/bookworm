# Bookworm

A book reader for Android phones and tablets: a glass library with solid books, pages that turn like paper, and a narrator that reads aloud.

[![The library by day on a tablet and a phone](docs/library.jpg)](https://github.com/sherazi5110/bookworm/releases/latest)

**[Download Bookworm 0.3 (APK)](https://github.com/sherazi5110/bookworm/releases/download/v0.3/Bookworm-v0.3.apk)** · [What is new](https://github.com/sherazi5110/bookworm/releases/latest) · [Watch the film of version 0.1](https://github.com/sherazi5110/bookworm/raw/downloads/Bookworm-v0.1.mp4)

This is an early test version. Please try it and tell me how it is.

## Try it

1. You need a phone or tablet with Android 10 or newer.
2. Open the APK on the device. Android asks once whether your browser may install apps; allow it.
3. Add a book of your own. Free ones are at [Project Gutenberg](https://www.gutenberg.org) and [Standard Ebooks](https://standardebooks.org).
4. For the natural voices, open Settings, Listening and download one. After that it reads without the internet.

Something is wrong, or you have an idea? Use Settings, About and help, Report a problem in the app, or [write an issue here](https://github.com/sherazi5110/bookworm/issues/new). Please say which device you have.

## Not perfect yet

- Comics and manga: who is speaking is sometimes wrong, and noises painted into black and white pages are mostly missed, unless you use an AI with your own key
- Sound effects sometimes do not fit, and are for English only
- The Urdu voice, and the reading of scanned Urdu pages, need work
- Hard scans in any language are still misread
- A novel is read by one voice; voices for each character are only in comics
- The menus are in English only
- The natural voices are large downloads
- Covers and details are not found for every book
- It has been tried on very few devices

## What it does

| | |
|---|---|
| ![The narrator with subtitles and story sounds](docs/listen.jpg) | ![A comic read aloud with a voice for each character](docs/comics.jpg) |
| ![Changing a cover](docs/covers.jpg) | ![The library at night](docs/night.jpg) |
| ![The reading view](docs/read.jpg) | ![The awards](docs/awards.jpg) |

- Reads PDF, EPUB, comics, text and more
- Finds the EPUB, Kindle, FB2 and comic files on the device by itself, if you allow access to the storage. It never opens other files, and nothing leaves the device
- Natural voices on the device, in 28 languages, downloaded when wanted
- A narrator's screen with subtitles, a sleep timer, and music behind the voice
- A voice model on the reader's own computer can read instead: any program that answers at `/v1/audio/speech` (`voice/Far.kt`). It is told the tone that suits the book and the sentence
- Tap a word in the open book to hear it from there; page numbers, running titles and front pages are left out if you like
- Poems are recited; English verse runs on where its sentences do, and old words are said whole
- Comics and manga (CBZ, CBR, CB7) as pages, panel by panel or as one strip, read aloud with a voice for each speaker
- English stories have sounds: what happens in a sentence is heard as it is read, from over 200 recordings; each kind can be turned off
- Manga is read from the right. With your own AI key (Settings, Integrations) comics get the right speakers, their names and feelings, and the noises
- Zoom, brightness, page and text colours, and a jump to any page, an easy-to-read font, a reading ruler, and warmer light after sunset
- Books are sorted into sections by their details, title and first pages
- Reads scanned Urdu, Persian and Arabic pages, on the device or with an AI and your own key
- Covers, spines and shelves to dress as you like
- Lamps, plants, clocks and figurines cut out of your own pictures for the shelves, with light under the glass in any colour
- Dictionary, highlights, awards and backup, all on the device
- A log of what the app did, kept on the device, and problem reports that become issues here; names of books and files are taken out first

## Privacy

Books, places and settings stay on the device. The app asks once whether it may help to improve Bookworm, and sends nothing unless you say yes. You can change your mind in Settings, Help, see what is waiting to be sent, and delete everything that was sent.

- **Problems and speed**: crashes, errors, how long the narrator took to start, slow screens, and which parts of the app are used
- **What your AI set right**, only with your own AI key: single words the device misread, and how often it was wrong about who speaks or missed a balloon

With it go the version of the app and of Android, the kind of device, and a number made by chance. Never sent: names of books, their sentences or pictures, keys, names or addresses. Notes are deleted after 180 days. What the server does is in [`server`](server); a build without `learn.url` in `local.properties` has none of this and never asks.

## Build

Android SDK 36 with NDK 29 and CMake, and JDK 17 or newer. The tests also need a C compiler on your computer:

    ./gradlew :app:assembleRelease
    ./gradlew :app:testDebugUnitTest

The app is in `app/build/outputs/apk/release/`.

## What is not here

The signing key, and a few cover fonts that are for personal use only. The app builds and runs without them: put your own fonts in `app/src/main/assets/personal-fonts`, and a key in `app/test-key.jks`. The tests that look at those fonts need them.

The voices are in [bookworm-voices](https://github.com/sherazi5110/bookworm-voices).

## Licence

Bookworm is free software under the [GNU General Public License, version 3](LICENSE). You may use it, study it, share it and change it. If you pass on Bookworm or something made from it, pass on its source under the same licence too. It comes without any warranty.

The app has to be under this licence as a whole, because the voice engine contains espeak-ng, which is GPL 3.

What others made keeps its own licence: the fonts, voices, sounds, music, dictionary, detectors and libraries. They are named with their licences in [`app/src/main/assets`](app/src/main/assets) (`font-licences.txt`, `voice-licences.txt`, `dictionary-licences.txt`), and in the app under the credits in Settings.

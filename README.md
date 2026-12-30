# Bookworm

A book reader for Android phones and tablets: a glass library with solid books, pages that turn like paper, and a narrator that reads aloud.

- Reads PDF, EPUB, comics, text and more
- Natural voices on the device, in 28 languages, downloaded when wanted
- A narrator's screen with subtitles, and music behind the voice
- A voice model on the reader's own computer can read instead: any program that answers at `/v1/audio/speech` (`voice/Far.kt`). It is told the tone that suits the book and the sentence
- Tap a word in the open book to hear it from there; page numbers, running titles and front pages are left out if you like
- Poems are recited; English verse runs on where its sentences do, and old words are said whole
- Comics and manga (CBZ, CBR, CB7) as pages, panel by panel or as one strip, read aloud with a voice for each speaker
- English stories have sounds: what happens in a sentence is heard as it is read, from over 200 recordings; each kind can be turned off
- Zoom, brightness, page and text colours, and a jump to any page
- Books are sorted into sections by their details, title and first pages
- Reads scanned Urdu, Persian and Arabic pages, on the device or with an AI and your own key
- Covers, spines and shelves to dress as you like
- Dictionary, highlights, awards and backup, all on the device
- A log of what the app did, kept on the device, and problem reports that become issues here; names of books and files are taken out first

## Build

Android SDK 36 and JDK 17 or newer:

    ./gradlew :app:assembleRelease
    ./gradlew :app:testDebugUnitTest

The app is in `app/build/outputs/apk/release/`.

## What is not here

The signing key, and a few cover fonts that are for personal use only. The app builds and runs without them: put your own fonts in `app/src/main/assets/personal-fonts`, and a key in `app/test-key.jks`. The tests that look at those fonts need them.

The voices are in [bookworm-voices](https://github.com/sherazi5110/bookworm-voices).

Licences of what the app uses are in `app/src/main/assets/*-licences.txt`.

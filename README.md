# LazyPie: Mini Games

An offline React Native CLI arcade for Android with 27 games. Unscramble a daily English word, play Tic-Tac-Toe against a friend or computer, solve Sudoku, match snacks or reorder sliding tiles.

Run npm ci, then npm start and npm run android in separate shells. Run npm test -- --runInBand for tests. The Android project uses JDK 17, SDK 37 and NDK 27.1.12297006. The iOS template is untested.

Add a component to the games array in App.js and put reusable rules in logic.js. Each round lives in memory. Daily Word cycles through the list by local calendar date. Sudoku varies one puzzle by permuting digits, rows and columns.

## Word Games

Open Word Games from Home. The library includes 22 new games, alongside the original Daily Word on Home.

- Letter Trails uses all 15 playable cells. Tap adjacent letters to trace three themed words. Tap the last tile to step back, clear the current selection, or undo a completed word. Hint outlines the next tile and can realign an alternative solution to free cells.
- Explore includes Word Search, Word Ladder, Word Families, Twin Tiles and Last to First.
- Build includes Vowel Drop, Trim Three, Letter Loom, Inside Story and Six Chances.
- Decode includes Number Key, Letter Shift, Dot Dash, Mirror Code and Pocket Dial.
- Think includes Polar Pairs, Same Sense, Sound Match, Two Halves, Outlier and Spell Check.

Each game uses its own session round counter, solved count and best time. Reset board restarts the clock for that puzzle. New round skips to another puzzle. Leaving clears the current moves. Scores disappear when the app process ends. Share result opens the system share sheet with the title and elapsed seconds. No accounts, remote leaderboard, backend or credentials are required.

The catalogue, word banks and puzzle generation live in words/rules.js. Library.js renders the category tabs and Play.js implements the boards and round controls. The finite banks cycle. Tests exercise each play mode through completion and check navigation, route geometry, word chains, clues and letter racks.

## Android release

Keep the upload key private. Create android/upload.properties locally with path pointing to the absolute PKCS12 file and password set to its password. The key alias is upload. Without these settings the release is unsigned.

From android run ./gradlew bundleRelease assembleRelease. Outputs appear under app/build/outputs. Check the application ID com.zeptik.lazypie and increment versionCode for each update.

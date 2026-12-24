# LazyPie: Mini Games

An offline React Native CLI arcade for Android with 28 games. Unscramble a daily English word, play Tic-Tac-Toe against a friend or computer, solve Sudoku, match snacks or reorder sliding tiles.

Run npm ci, then npm start and npm run android in separate shells. Run npm test -- --runInBand for tests. The Android project uses JDK 17, SDK 37 and NDK 27.1.12297006. The iOS template is untested.

Add a component to the games array in App.js and put reusable rules in logic.js. Each round lives in memory. Daily Word cycles through the list by local calendar date. Sudoku varies one puzzle by permuting digits, rows and columns.

## Windward (Android)

Open the Simulation tile and choose Delta or Dart. Drag in the sky to steer. The kite aims a little above the fingertip. Hold Pull to lower the kite or Release to climb. A second finger can operate the reel. The bar above the controls shows tension.

- Gate run times a course through eight rings. Best time is stored locally.
- Sky duel ends at three cuts. Cross the other line, then tap Cut before the opponent reacts. Fly into the loose kite for a 50-point bonus. Each successful cut earns 100 points.
- Pause with the upper-right button or Android Back. Returning to the hangar lets you change the kite, daylight and opponent speed.

Windward uses OpenGL ES 2.0 to render perspective sail meshes, bending tails and course rings over an original generated Delhi rooftop backdrop. Canvas draws the hand, projected strings and controls. Pinch in a duel to zoom. Pull and Release change both height and range. The skyline is a fixed image with limited camera travel. No map downloads are needed. Flight.kt advances the simulation in fixed steps. To check the physics after an Android release build, run the command in android/checks/FlightCheck.java with the Kotlin classes and Kotlin standard library on the classpath.

### Tilt and local duels

Choose Customize in the hangar to save a sail color, adjust tilt speed or toggle vibration. Feedback follows Android system settings. On a typical home Wi-Fi network, Join pre-fills the shared address prefix. Complete the address and enter the six-digit code.

On devices with Android rotation sensors, select Tilt in the hangar. Hold the phone steady at launch, then tilt to steer. Center resets neutral. Drag temporarily takes priority. Touch remains available on phones without motion sensors.

Install the same build on both Android phones and connect them to the same trusted private IPv4 Wi-Fi network. On both devices select Wi-Fi duel. One player chooses Host, the other chooses Join and enters the displayed address and six-digit code. No cloud service, port forwarding or internet connection is needed. Guest Wi-Fi with client isolation may prevent pairing. A new room is needed after disconnection. Host waits up to two minutes per connection attempt.

Both players see their own kite on the left initially. Cross the lines and tap Cut. The host scores the first valid cut. Simultaneous cuts cancel each other. First to three wins. Pause stops both players until both resume. Return to the hangar to disconnect. Pinch zoom and catching loose kites are solo features.

The host listens on the selected Wi-Fi interface only (TCP port 45327). The room code prevents accidental joins. Messages are unencrypted. Use a trusted network. RoomCheck.java exercises both peers on loopback with the same classpath as FlightCheck.java.

## Word Games

Open Word Games from Home. The library includes 22 new games, alongside the original Daily Word on Home.

- Letter Trails uses all 15 playable cells. Drag through adjacent letters and lift to submit. Slide back over the last step to undo. Individual taps also work. Tap the last tile to step back, clear the current selection, or undo a completed word. Hint outlines the next tile and can realign an alternative solution to free cells.
- Explore includes Word Search, Word Ladder, Word Families, Twin Tiles and Last to First.
- Build includes Vowel Drop, Trim Three, Letter Loom, Inside Story and Six Chances.
- Decode includes Number Key, Letter Shift, Dot Dash, Mirror Code and Pocket Dial.
- Think includes Polar Pairs, Same Sense, Sound Match, Two Halves, Outlier and Spell Check.

Each game uses its own session round counter, solved count and best time. Reset board restarts the clock for that puzzle. New round skips to another puzzle. Leaving clears the current moves. Scores disappear when the app process ends. Share result opens the system share sheet with the title and elapsed seconds. No accounts, remote leaderboard, backend or credentials are required.

The catalogue, word banks and puzzle generation live in words/rules.js. Library.js renders the category tabs and Play.js implements the boards and round controls. The finite banks cycle. Tests exercise each play mode through completion and check navigation, route geometry, word chains, clues and letter racks.

## Android release

Keep the upload key private. Create android/upload.properties locally with path pointing to the absolute PKCS12 file and password set to its password. The key alias is upload. Without these settings the release is unsigned.

From android run ./gradlew bundleRelease assembleRelease. Outputs appear under app/build/outputs. Check the application ID com.zeptik.lazypie and increment versionCode for each update.

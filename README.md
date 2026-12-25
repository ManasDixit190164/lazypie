# LazyPie: Mini Games

An offline React Native CLI arcade for Android with 28 games. Unscramble a daily English word, play Tic-Tac-Toe against a friend or computer, solve Sudoku, match snacks or reorder sliding tiles.

Run npm ci, then npm start and npm run android in separate shells. Run npm test -- --runInBand for tests. The Android project uses JDK 17, SDK 37 and NDK 27.1.12297006. The iOS template is untested.

Add a component to the games array in App.js and put reusable rules in logic.js. Each round lives in memory. Daily Word cycles through the list by local calendar date. Sudoku varies one puzzle by permuting digits, rows and columns.

## Windward (Android)

Open the Simulation tile to enter Windward, a first-person kite battle game in plain English. The home screen follows the LazyPie layout: a back arrow, a Profile (person) button and a Settings (sliders) button at the top, a large Kite Battle card with a Play button, and cards for Tournament, Gate Run, Wi-Fi Duel and My Kite.

- **Kite Battle** is played offline against several computer kites at once. Each level sets a goal, the number of kites to cut. You have 3 lives (kites) per level. Clear the goal to unlock the next level. Level 1 has 3 rival kites and a goal of 3; levels add kites (up to 6), raise the goal (up to 8) and make rivals attack sooner and dodge more. Each level is flown from its own Indian rooftop at its own time of day and weather, shown on the Kite Battle card (for example Jaipur · Day · Clear). Results show stars (lives left), catches, kites lost and XP.
- **Tournament** is a ladder of six named rivals, one per round: Rohan (Calm), Meera (Sneaky, crosses low near your hand), Kabir (Aggressive), Anjali (Defensive), Vikram (Fast) and Ustad Salim (Champion) in the final. Each match is flown from the rival's home rooftop against that one flyer; the first to cut 3 kites wins and each side has 3 kites. A loss replays the same match. Winning the final adds a 1,000 XP title bonus and starts the next season, where every rival is tougher and flies at a different hour and weather. A match win pays 250 XP plus 75 per round and 100 per season after the first.
- **Wi-Fi Duel** connects two phones on the same trusted local network. First to three cuts wins.
- **Gate Run** times a flight through 8 gold rings on the Easy, Zigzag or Sky high course. Each course keeps its best time and medal.
- **My Kite** chooses the Classic (steady) or Fighter (fast turns) kite, a Light, Standard or Strong line, no tail, a short tail or a long tail, and one of eight sail colors. The line changes steering, tension and cut strength.
- **Unlocks**: some options unlock as total XP grows, and XP is never spent. Pink color 500 XP, Long tail 1,000, Blue 1,500, Fighter kite 2,500, Gold 4,000, Strong line 5,000, Orange 7,000, Green 10,000 and Purple 15,000 XP. Locked options show a lock and their XP. My Kite shows the next unlock, the home card shows NEW after an unlock, and the results panel lists new unlocks. Gear chosen before unlocks existed stays available.
- **Level map**: All levels on the Kite Battle card opens a grid of levels with the best stars (lives left) for each. Any cleared level can be replayed; levels beyond the next one stay locked.
- **Daily challenges**: three challenges per local calendar day, generated from the date with no server. Examples: cut kites, catch falling kites, clear levels, clear a level without losing a kite, finish Gate Runs (one within 45 seconds), fly for a number of minutes, or cut kites with the Fighter kite once it is unlocked. Each finished challenge adds 200 to 400 XP straight away. Progress counts finished rounds and resets at midnight. Tournament matches count toward cut, catch and air time challenges but not toward clearing levels.
- **Profile** shows the level reached, XP, kites cut, caught and lost, levels cleared, duel wins, air time, the best gate time, matches won and tournament titles.
- **Settings** is its own screen: sound effects, background music, tilt steering and speed, vibration, Location & weather, graphics (Low, Medium, High) and How to play.
- **Location & weather** picks the rooftop (Each level, Old Delhi, Jaipur, Jodhpur, Varanasi, City roof, Coast or Sunset), the time of day (Auto, Morning, Day, Evening, Night) and the weather (Auto, Clear, Cloudy, Windy, Rain). Auto follows each Kite Battle level. The four Indian rooftops have a live sky, so time of day and weather change them; the three 360° places keep the light they were photographed in and only change weather. Gate Run uses Clear weather when weather is Auto so best times stay comparable, Wi-Fi duels always use clear-weather wind so both phones match, and tournament matches use each rival's rooftop.

Drag in the sky to steer. Hold Pull to tighten the line: the kite climbs and comes closer. Hold Release to give slack: the kite drifts down and away. Cross a rival's line and wait for the lines to lock (the gold ring at the crossing fills), then tap Cut. A tight line cuts; a slack line fails. A rival that attacks your line shows a red ring at the crossing; cut it first or fly away before the ring fills. Fly into a falling kite to catch it for 50 bonus points. The pause button (top left) or Android Back opens Resume, Restart and Main menu. The first battle and the first gate run start with a short lesson, during which rivals do not attack.

The fixed-step flight model includes travelling gust cells, altitude shear, aerodynamic lift and drag, sail flutter, line load and slack. Weather scales the breeze and gusts: Cloudy is a little calmer, Rain is gustier and Windy swings the hardest. The HUD shows wind speed, line tension, the cut and goal count and lives left.

Sound is synthesized on the device by KiteSynth.kt, so there are no audio files: a soft background music bed, wind that grows with the breeze and gusts, sail flutter, reel clicks, line friction while lines are crossed, rain on the rooftops, thunder that follows each lightning flash, and short sounds for cuts, lost kites, catches, rings, level clear and level failed. Sound effects and background music can be switched off separately in Settings.

Windward uses OpenGL ES 2.0 to render Indian rooftop photos and 360° panoramic rooftops with shaded sailcloth, several rival sail designs, flexing tails and a first-person camera. On the Indian rooftops the photo's sky is masked and replaced by a drawn sky with drifting clouds, sun or moon, stars at night and rain streaks, and the city is graded to match the hour and weather. Rain brings lightning flashes. People fly kites from the other rooftops: each rival kite and each distant kite has a flyer holding a spool, who reacts when a kite is cut and cheers after cutting your line. Tournament rivals show their name below them. At night small lanterns hang under the kites. The Indian photos are openly licensed (CC BY-SA and CC BY) and the 360° places are CC0; see android/ASSETS.md for attribution. High uses native resolution and up to 4x MSAA on supported devices; Medium and Low reduce render resolution and distant scenery. Canvas draws the hand, tensioned strings, menus and controls; the drawn buttons are exposed to TalkBack. Pinch in a battle to zoom. No map downloads are needed.

Flight.kt advances the simulation in fixed steps. To check the physics and sound after an Android build, run android/checks/FlightCheck.java, android/checks/AudioCheck.java, android/checks/ProgressCheck.java and android/checks/WorldCheck.java from the android folder with java -ea and the compiled Kotlin classes (app/build/tmp/kotlin-classes/debug) plus the Kotlin standard library on the classpath.

### Tilt and local duels

On devices with Android rotation sensors, turn on Tilt steering in Settings. Hold the phone steady at launch, then tilt to steer. Center resets neutral. Drag temporarily takes priority. Touch remains available on phones without motion sensors. Vibration follows Android system settings.

Install the same build on both Android phones and connect them to the same trusted private IPv4 Wi-Fi network. On both devices choose Wi-Fi Duel. One player chooses Create room, the other chooses Join room and enters the address and six-digit code shown on the first phone. On a typical home network, Join room pre-fills the shared address prefix. No cloud service, port forwarding or internet connection is needed. Guest Wi-Fi with client isolation may prevent pairing. A new room is needed after disconnection. The room waits up to two minutes per connection attempt.

Both players see their own kite on the left initially. Cross the lines and tap Cut. The phone that created the room scores the first valid cut. Simultaneous cuts cancel each other. First to three wins. Pause stops both players until both resume. Leave duel or Main menu disconnects. Pinch zoom and catching loose kites are solo features.

The phone that creates the room listens on the selected Wi-Fi interface only (TCP port 45327). The room code prevents accidental joins. Messages are unencrypted. Use a trusted network. RoomCheck.java exercises both peers on loopback with the same classpath as FlightCheck.java.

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

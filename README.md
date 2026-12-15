# LazyPie: Mini Games

An offline React Native CLI arcade for Android. Unscramble a daily English word, play Tic-Tac-Toe against a friend or computer, solve Sudoku, match snacks or reorder sliding tiles.

Run npm ci, then npm start and npm run android in separate shells. Run npm test -- --runInBand for tests. The Android project uses JDK 17, SDK 37 and NDK 27.1.12297006. The iOS template is untested.

Add a component to the games array in App.js and put reusable rules in logic.js. Each round lives in memory. Daily Word cycles through the list by local calendar date. Sudoku varies one puzzle by permuting digits, rows and columns.

## Android release

Keep the upload key private. Create android/upload.properties locally with path pointing to the absolute PKCS12 file and password set to its password. The key alias is upload. Without these settings the release is unsigned.

From android run ./gradlew bundleRelease assembleRelease. Outputs appear under app/build/outputs. Check the application ID com.zeptik.lazypie and increment versionCode for each update.

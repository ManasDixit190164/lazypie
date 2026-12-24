import Play from './words/Play';
import { catalog } from './words/rules';
import Home from './Home';
import { Launch, Reveal } from './Motion';
import React, { useState, useEffect } from 'react';
import {
  View,
  Text,
  Pressable,
  ScrollView,
  BackHandler,
  StatusBar,
} from 'react-native';
import { SafeAreaProvider, SafeAreaView } from 'react-native-safe-area-context';
import {
  snackNames,
  memoryDeck,
  shuffle,
  winner,
  bot,
  sudoku,
  near,
  slide,
} from './logic';
const ink = '#26223e',
  cream = '#fff9ed',
  orange = '#ff9863',
  mint = '#8be0bf',
  purple = '#c2abff',
  sun = '#ffda72',
  pink = '#ffaac5';
const row = { flexDirection: 'row', alignItems: 'center', gap: 8 },
  center = { alignItems: 'center', justifyContent: 'center' };
function T({ children, size = 16, color = ink, style }) {
  return (
    <Text style={[{ fontSize: size, fontWeight: '800', color }, style]}>
      {children}
    </Text>
  );
}
function Button({ children, onPress, bg = ink, style, label }) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={label}
      onPress={onPress}
      style={({ pressed }) => [
        center,
        {
          backgroundColor: bg,
          borderRadius: 15,
          padding: 13,
          opacity: pressed ? 0.8 : 1,
          transform: [{ scale: pressed ? 0.96 : 1 }],
        },
        style,
      ]}
    >
      {typeof children === 'string' ? (
        <T color={bg === ink ? cream : ink}>{children}</T>
      ) : (
        children
      )}
    </Pressable>
  );
}
function Grid({ n, a, tap, color, size = 30, describe, renderFace }) {
  return (
    <View
      style={{
        flexDirection: 'row',
        flexWrap: 'wrap',
        backgroundColor: ink,
        padding: 4,
        borderRadius: 16,
      }}
    >
      {a.map((v, i) => (
        <View
          key={i}
          style={{
            width: 100 / n + '%',
            aspectRatio: 1,
            padding: n === 9 ? 1 : 3,
            borderLeftWidth: n === 9 && i % 3 === 0 ? 2 : 0,
            borderTopWidth: n === 9 && i % 27 < 9 ? 2 : 0,
            borderColor: ink,
          }}
        >
          <Button
            label={
              'Cell ' +
              (i + 1) +
              ', ' +
              (describe ? describe(v, i) : v || 'blank')
            }
            style={{
              flex: 1,
              width: '100%',
              padding: 0,
              borderRadius: n === 9 ? 3 : 10,
            }}
            bg={color(i)}
            onPress={() => tap(i)}
          >
            {renderFace ? renderFace(v) : <T size={size}>{v || ''}</T>}
          </Button>
        </View>
      ))}
    </View>
  );
}
function Tic() {
  const [a, set] = useState(Array(9).fill('')),
    [solo, mode] = useState(true);
  const line = winner(a),
    turn = a.filter(Boolean).length % 2 ? 'O' : 'X';
  return (
    <>
      <View style={row}>
        {['Vs computer', 'Two players'].map((v, i) => (
          <Button
            key={v}
            bg={solo === !i ? ink : purple}
            onPress={() => {
              mode(!i);
              set(Array(9).fill(''));
            }}
          >
            {v}
          </Button>
        ))}
      </View>
      <T size={22}>
        {line
          ? a[line[0]] + ' wins!'
          : !a.includes('')
          ? 'Draw!'
          : turn + ' to play'}
      </T>
      <Grid
        n={3}
        size={44}
        a={a}
        color={i =>
          line?.includes(String(i))
            ? sun
            : a[i] === 'X'
            ? mint
            : a[i]
            ? pink
            : cream
        }
        tap={i => {
          if (a[i] || line) return;
          const b = a.slice();
          b[i] = turn;
          if (solo && !winner(b) && b.includes('')) b[bot(b)] = 'O';
          set(b);
        }}
      />
    </>
  );
}
function snackFace(symbol) {
  if (symbol === '?') return <T size={30}>?</T>;
  return (
    <>
      <Text style={{ fontSize: 26, color: ink }} maxFontSizeMultiplier={1.15}>
        {symbol}
      </Text>
      <Text
        numberOfLines={1}
        adjustsFontSizeToFit
        style={{ fontSize: 12, fontWeight: '800', color: ink, maxWidth: '96%' }}
      >
        {snackNames[symbol]}
      </Text>
    </>
  );
}
function Match() {
  const [deck] = useState(memoryDeck),
    [open, show] = useState([]),
    [done, save] = useState([]),
    [moves, count] = useState(0);
  useEffect(() => {
    if (open.length === 2) {
      const id = setTimeout(() => show([]), 750);
      return () => clearTimeout(id);
    }
  }, [open]);
  const total = deck.length / 2;
  const won = done.length === deck.length;
  const score =
    done.length / 2 +
    ' / ' +
    total +
    ' pairs · ' +
    moves +
    (moves === 1 ? ' turn' : ' turns');
  return (
    <>
      <View
        accessibilityLiveRegion="polite"
        accessible
        accessibilityLabel={(won ? 'All matched! ' : '') + score}
      >
        {won && <T size={24}>All matched!</T>}
        <T>{score}</T>
      </View>
      <Grid
        n={4}
        renderFace={snackFace}
        describe={(v, i) =>
          v === '?'
            ? 'face down'
            : snackNames[v] + (done.includes(i) ? ', matched' : ', face up')
        }
        a={deck.map((v, i) => (done.includes(i) || open.includes(i) ? v : '?'))}
        color={i => (done.includes(i) ? mint : open.includes(i) ? cream : pink)}
        tap={i => {
          if (open.length === 2 || done.includes(i) || open.includes(i)) return;
          if (open.length) {
            count(moves + 1);
            if (deck[i] === deck[open[0]]) {
              save([...done, ...open, i]);
              show([]);
              return;
            }
          }
          show([...open, i]);
        }}
      />
    </>
  );
}
function Slide() {
  const [a, set] = useState(slide),
    [m, count] = useState(0),
    win = a.join('') === '123456780';
  return (
    <>
      <T>
        {win ? 'Solved!' : 'Tap beside the gap to order 1–8'} · {m} moves
      </T>
      <Grid
        n={3}
        a={a}
        color={i => (!a[i] ? ink : a[i] === i + 1 ? mint : sun)}
        tap={i => {
          const z = a.indexOf(0);
          if (win || !near(i, z)) return;
          const b = a.slice();
          b[z] = a[i];
          b[i] = 0;
          set(b);
          count(m + 1);
        }}
      />
    </>
  );
}
function Sudoku() {
  const [[p, s]] = useState(sudoku),
    [a, set] = useState(p),
    [k, select] = useState(p.indexOf(0));
  const win = a.every((v, i) => s[i] === v);
  function put(v) {
    if (!p[k] && !win) set(a.map((x, i) => (i === k ? v : x)));
  }
  return (
    <>
      <T>{win ? 'Perfect grid!' : 'Fill each row, column and box with 1–9'}</T>
      <Grid
        n={9}
        a={a}
        size={17}
        color={i =>
          a[i] && a[i] !== s[i]
            ? pink
            : i === k
            ? sun
            : p[i]
            ? '#e6def8'
            : a[i]
            ? mint
            : cream
        }
        tap={i => {
          if (!p[i]) select(i);
        }}
      />
      <View style={{ ...row, gap: 3 }}>
        {Array.from({ length: 9 }, (_, i) => (
          <Button
            key={i}
            style={{ flex: 1, paddingHorizontal: 0 }}
            onPress={() => put(i + 1)}
          >
            {String(i + 1)}
          </Button>
        ))}
      </View>
      <View style={row}>
        <Button bg={purple} onPress={() => put(0)}>
          Erase
        </Button>
        <Button bg={sun} onPress={() => put(s[k])}>
          Hint
        </Button>
        <T>Pink = retry</T>
      </View>
    </>
  );
}
const words =
  'MANGO TIGER PIZZA CRICKET ROCKET PLANET SUNSET TEMPLE BEACH PICKLE FOREST RAINBOW LEMON CASTLE GUITAR BASKET COOKIE COFFEE SCHOOL BOTTLE MIRROR CAMERA SPICE HORSE ELEPHANT GARDEN MARKET PILLOW SILVER MONKEY BREAD RIVER BRIDGE BANANA POCKET BUTTER ORANGE WINTER SPRING SUGAR FLOWER CLOUD HONEY MUSIC KITCHEN WINDOW JUNGLE TRAIN PENCIL ISLAND TURTLE SUMMER POTATO PEPPER PEANUT COCONUT PHONE CANDLE WATER COTTON MOUNTAIN DIAMOND'.split(
    ' ',
  );
function Word() {
  const d = new Date(),
    day = Date.UTC(d.getFullYear(), d.getMonth(), d.getDate()) / 86400000;
  const answer = words[day % words.length];
  const [bag, mix] = useState(() => [
      ...(answer.slice(2) + answer.slice(0, 2)),
    ]),
    [pick, set] = useState([]),
    [hint, reveal] = useState(0);
  const guess = pick.map(i => bag[i]).join(''),
    win = guess === answer;
  return (
    <>
      <T>{d.toDateString()}</T>
      <T size={23}>
        {win
          ? 'Solved!'
          : guess.length === answer.length
          ? 'Try another order'
          : 'Unscramble the letters'}
      </T>
      <View style={{ ...row, gap: 3 }}>
        {bag.map((_, i) => (
          <Button
            key={i}
            style={{ flex: 1, paddingHorizontal: 0 }}
            bg={win ? mint : sun}
            onPress={() => !win && set(pick.filter((_, j) => j !== i))}
          >
            {guess[i] || '_'}
          </Button>
        ))}
      </View>
      <View style={{ ...row, gap: 3 }}>
        {bag.map((v, i) => (
          <Button
            key={i}
            style={{ flex: 1, paddingHorizontal: 0 }}
            bg={pick.includes(i) ? '#ded9cf' : ink}
            onPress={() => !pick.includes(i) && set([...pick, i])}
          >
            {v}
          </Button>
        ))}
      </View>
      {win ? (
        <T>Come back tomorrow for a new word.</T>
      ) : (
        <>
          <T>Tap a letter above to return it.</T>
          <View style={row}>
            <Button
              bg={purple}
              onPress={() => {
                set([]);
                mix(shuffle(bag));
              }}
            >
              Shuffle
            </Button>
            <Button
              bg={mint}
              onPress={() => reveal(Math.min(hint + 1, answer.length - 1))}
            >
              Hint
            </Button>
          </View>
          <T>{hint ? 'Starts with ' + answer.slice(0, hint) : ''}</T>
        </>
      )}
    </>
  );
}
const privacy =
  'LazyPie works offline. No account is required. Solo games need no network. In an optional Windward Wi-Fi duel, the two phones exchange local network addresses, a room code, controls, kite positions and scores directly. Use a trusted Wi-Fi network. The connection is not encrypted. No game data is sent to a cloud server. Motion readings for tilt controls stay on your device. Game moves are held in memory and cleared when you leave the game. The daily puzzle uses your device date. Windward best scores and tilt preference are saved on this device. Word game scores stay in memory for this session. Share result opens your device share sheet with the game title and time. There are no advertising or analytics services in this version.\n\nParents and guardians may contact ZEPTIK APPS at contact.zeptik@gmail.com. Please do not send personal information about children.\n\nEffective 24 December 2026.';
const games = [
  ['Daily Word', 'Solve today’s word', orange, Word],
  ['Tic-Tac-Toe', 'Solo or pass and play', mint, Tic],
  ['Sudoku', 'Fill the 9 × 9 grid', purple, Sudoku],
  [
    'Memory Match',
    `Find ${Object.keys(snackNames).length} snack pairs`,
    pink,
    Match,
  ],
  ['Slide Eight', 'Order the tiles', sun, Slide],
];
export default function App() {
  const [origin, setOrigin] = useState(-1);
  const [tracing, lock] = useState(false);
  const [offsets] = useState(() =>
    catalog.map(() => Math.floor(Math.random() * 720)),
  );
  const [category, select] = useState(0);
  const [scores, saveScores] = useState({});
  const [rounds, update] = useState({});
  const [feedback, setFeedback] = useState(true);
  const [id, go] = useState(-1),
    [round, reset] = useState(0);
  useEffect(() => {
    const sub = BackHandler.addEventListener('hardwareBackPress', () => {
      if (id === -1) return false;
      if (id >= 5 && scores[id]?.last === (rounds[id] || 0))
        update(prev => ({ ...prev, [id]: (prev[id] || 0) + 1 }));
      go(id >= 5 ? origin : -1);
      return true;
    });
    return () => sub.remove();
  }, [id, scores, rounds, origin]);
  const entry = catalog[id - 5];
  const [title, , color, Game] = entry
    ? [entry[1], null, entry[3], Play]
    : games[id] || [];
  const index = rounds[id] || 0;
  const next = () =>
    entry
      ? update(prev => ({ ...prev, [id]: (prev[id] || 0) + 1 }))
      : reset(round + 1);
  return (
    <SafeAreaProvider>
      <Launch>
        <StatusBar barStyle="dark-content" />
        {!Game ? (
          <Home
            library={id === -3}
            category={category}
            select={select}
            feedback={feedback}
            setFeedback={setFeedback}
            games={games}
            go={target => {
              setOrigin(id);
              go(target);
            }}
            settings={id === -2}
            privacy={privacy}
          />
        ) : (
          <SafeAreaView
            style={{ flex: 1, backgroundColor: entry ? '#f6f4ff' : cream }}
          >
            <ScrollView
              scrollEnabled={!tracing}
              key={entry ? id + '-' + index : id}
              contentContainerStyle={{
                width: '100%',
                maxWidth: 490,
                alignSelf: 'center',
                padding: 19,
                gap: 16,
              }}
            >
              <View style={{ ...row, justifyContent: 'space-between' }}>
                <Button
                  onPress={() => {
                    if (entry && scores[id]?.last === index) next();
                    go(entry ? origin : -1);
                  }}
                >
                  {entry && origin === -3 ? '‹ Words' : '‹ Games'}
                </Button>
                <Button bg={color} onPress={next}>
                  {id === 0 ? 'Restart' : 'New round'}
                </Button>
              </View>
              <T size={34}>{title}</T>
              <Reveal key={round}>
                <View style={{ gap: 16 }}>
                  {entry ? (
                    <Play
                      lock={lock}
                      score={scores[id]}
                      record={(seconds, won) =>
                        saveScores(prev => {
                          const old = prev[id] || {
                            wins: 0,
                            played: 0,
                            best: Infinity,
                          };
                          return {
                            ...prev,
                            [id]: {
                              last: index,
                              played: old.played + 1,
                              wins: old.wins + Number(won),
                              best: won
                                ? Math.min(old.best, seconds)
                                : old.best,
                            },
                          };
                        })
                      }
                      offset={offsets[id - 5]}
                      game={entry}
                      index={index}
                      next={next}
                    />
                  ) : (
                    <Game />
                  )}
                </View>
              </Reveal>
            </ScrollView>
          </SafeAreaView>
        )}
      </Launch>
    </SafeAreaProvider>
  );
}

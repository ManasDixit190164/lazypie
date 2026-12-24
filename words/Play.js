import { TraceBoard } from './TraceBoard';
import React, { useState, useEffect } from 'react';
import { View, Text, Pressable, StyleSheet, Share } from 'react-native';
import { alphabet, adjacent, makeRound, encode } from './rules';
import { Reveal } from '../Motion';

const ink = '#272541',
  lilac = '#e3dbff',
  mint = '#aceddb',
  rose = '#ffcbcc',
  paper = '#fff',
  gold = '#ffe4a6';
const colors = [mint, gold, '#ffcbdc'];
const s = StyleSheet.create({
  row: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 7,
    justifyContent: 'center',
  },
  panel: {
    backgroundColor: '#ffffffd9',
    borderRadius: 22,
    padding: 16,
    gap: 12,
    borderWidth: 1,
    borderColor: 'white',
  },
  text: { color: ink, fontSize: 16, fontWeight: '600', textAlign: 'center' },
  big: { fontSize: 24, fontWeight: '800', letterSpacing: 1 },
  key: {
    minWidth: 42,
    minHeight: 46,
    borderRadius: 13,
    paddingHorizontal: 9,
    paddingVertical: 9,
    justifyContent: 'center',
    alignItems: 'center',
  },
  line: { flexDirection: 'row', gap: 5 },
  square: {
    flex: 1,
    aspectRatio: 1,
    borderRadius: 12,
    alignItems: 'center',
    justifyContent: 'center',
  },
});
function Label({ children, big = false }) {
  return <Text style={[s.text, big && s.big]}>{children}</Text>;
}
function Key({
  children,
  onPress,
  disabled = false,
  bg = lilac,
  label,
  style,
}) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={label || String(children)}
      disabled={disabled}
      accessibilityState={{ disabled }}
      onPress={onPress}
      style={({ pressed }) => [
        s.key,
        { backgroundColor: bg, opacity: pressed ? 0.6 : 1 },
        style,
      ]}
    >
      <Text style={[s.text, { color: bg === ink ? paper : ink }]}>
        {children}
      </Text>
    </Pressable>
  );
}
function Time({ start, end }) {
  const [now, set] = useState(start);
  useEffect(() => {
    if (end) return;
    const t = setInterval(() => set(Date.now()), 1000);
    return () => clearInterval(t);
  }, [end]);
  const secs = Math.max(
    0,
    end
      ? Math.max(1, Math.ceil((end - start) / 1000))
      : Math.floor((now - start) / 1000),
  );
  return (
    <Label>
      {Math.floor(secs / 60)}:{String(secs % 60).padStart(2, '0')}
    </Label>
  );
}
function Trails({ p, hunt, win, lock }) {
  const [path, pick] = useState([]),
    [found, save] = useState([]),
    [cue, mark] = useState(null),
    [note, say] = useState('');
  const { words, n, cells, paths } = p;
  const spell = a => a.map(i => cells[i]).join('');
  const owner = i => found.findIndex(a => a.includes(i));
  function tap(i) {
    mark(null);
    say('');
    if (path[path.length - 1] === i) {
      pick(path.slice(0, -1));
      return;
    }
    if (path.includes(i) || owner(i) >= 0) return;
    const next = [...path, i];
    if (path.length) {
      const last = path[path.length - 1],
        dx = (i % n) - (last % n),
        dy = Math.floor(i / n) - Math.floor(last / n);
      if (
        hunt
          ? Math.max(Math.abs(dx), Math.abs(dy)) !== 1 ||
            (path.length > 1 && i - last !== path[1] - path[0])
          : !adjacent(last, i)
      ) {
        say(
          hunt ? 'Follow a straight line.' : 'Use a tile beside the last one.',
        );
        return;
      }
    }
    accept(next);
  }
  function accept(next, tile, before) {
    if (tile !== undefined && before[before.length - 1] === tile) {
      pick(before.slice(0, -1));
      return;
    }
    mark(null);
    say('');
    const word = spell(next);
    if (words.includes(word) && !found.some(a => spell(a) === word)) {
      save([...found, next]);
      pick([]);
      say(word + ' found!');
      if (found.length === 2) win(words.join(' · '));
      return;
    }
    if (next.length > 6) {
      say('Undo a tile or clear the path.');
      return;
    }
    pick(next);
  }
  const BoardSurface = hunt ? View : TraceBoard;
  function hint() {
    // Restore canonical positions if an alternative spelling used another route's cells.
    const solved = found.map(a => paths[words.indexOf(spell(a))]);
    save(solved);
    const remaining = paths.filter(a => !solved.includes(a));
    const target = remaining.find(a => path.every((v, j) => a[j] === v));
    if (!target) pick([]);
    mark(target ? target[path.length] : remaining[0][0]);
    say('Tap the outlined tile.');
  }
  return (
    <>
      <Label>
        {hunt
          ? 'Tap consecutive letters in a straight line, including diagonals.'
          : 'Slide across touching letters. Trace back to undo. Use every tile once.'}
      </Label>
      <View style={s.panel}>
        <Label>
          {p.theme} · {found.length} / 3
        </Label>
        <View style={s.row}>
          {words.map(w => (
            <View
              key={w}
              style={{
                padding: 6,
                backgroundColor: found.some(a => spell(a) === w)
                  ? mint
                  : '#f3f0fe',
                borderRadius: 8,
              }}
            >
              <Label>
                {hunt || found.some(a => spell(a) === w)
                  ? w
                  : '•'.repeat(w.length)}
              </Label>
            </View>
          ))}
        </View>
        <BoardSurface
          {...(hunt
            ? { style: { gap: 5 } }
            : { cells, found, path, preview: pick, commit: accept, lock })}
        >
          {Array.from({ length: n }, (_, row) => (
            <View key={row} style={s.line}>
              {cells.slice(row * n, row * n + n).map((v, col) => {
                const i = row * n + col,
                  a = owner(i),
                  b = path.indexOf(i),
                  route = a >= 0 ? found[a] : path,
                  step = route.indexOf(i);
                return (
                  <Pressable
                    key={i}
                    accessibilityRole="button"
                    accessibilityLabel={
                      'Tile ' +
                      (i + 1) +
                      ', ' +
                      (v || 'blocked') +
                      (a >= 0 ? ', solved' : b >= 0 ? ', selected' : '') +
                      (cue === i ? ', hint' : '')
                    }
                    disabled={!v || a >= 0}
                    onPress={() => tap(i)}
                    style={[
                      s.square,
                      {
                        backgroundColor: !v
                          ? '#44415c'
                          : a >= 0
                          ? colors[a]
                          : b >= 0
                          ? lilac
                          : '#f2effb',
                        borderWidth: cue === i ? 3 : 1,
                        borderColor: cue === i ? '#7a47ba' : '#e1dbef',
                      },
                    ]}
                  >
                    <Text
                      maxFontSizeMultiplier={1.2}
                      style={[s.text, { fontSize: hunt ? 16 : 22 }]}
                    >
                      {v}
                    </Text>
                    {!hunt &&
                      step >= 0 &&
                      [route[step - 1], route[step + 1]]
                        .filter(v => v !== undefined)
                        .map(v => (
                          <View
                            key={v}
                            pointerEvents="none"
                            style={{
                              position: 'absolute',
                              backgroundColor: a >= 0 ? colors[a] : lilac,
                              ...(Math.abs(i - v) === 1
                                ? {
                                    height: 16,
                                    width: 10,
                                    [v > i ? 'right' : 'left']: -7,
                                  }
                                : {
                                    height: 10,
                                    width: 16,
                                    [v > i ? 'bottom' : 'top']: -7,
                                  }),
                            }}
                          />
                        ))}
                    {step >= 0 && (
                      <Text
                        allowFontScaling={false}
                        style={{
                          position: 'absolute',
                          right: 3,
                          top: 0,
                          fontSize: 10,
                          color: ink,
                        }}
                      >
                        {step + 1}
                      </Text>
                    )}
                  </Pressable>
                );
              })}
            </View>
          ))}
        </BoardSurface>
        <Label>{spell(path) || 'Choose a starting tile'}</Label>
        <View style={s.row}>
          <Key
            onPress={() => {
              if (path.length) pick(path.slice(0, -1));
              else save(found.slice(0, -1));
              say('');
              mark(null);
            }}
          >
            Undo
          </Key>
          <Key
            onPress={() => {
              pick([]);
              say('');
              mark(null);
            }}
          >
            Clear
          </Key>
          <Key bg={gold} onPress={hint}>
            Hint
          </Key>
        </View>
        <Text accessibilityLiveRegion="polite" style={s.text}>
          {note}
        </Text>
      </View>
    </>
  );
}
function Board({ id, p, win }) {
  const [picked, set] = useState([]),
    [done, save] = useState([]),
    [note, say] = useState(''),
    [turns, count] = useState(0);
  const pair = id === 'pairs',
    sets = id === 'sets',
    link = id === 'chain',
    items = p.items;
  const route = p.route || [];
  const used = picked.map(i => items[i]);
  function tap(i) {
    say('');
    if (pair) {
      if (picked.length !== 1) {
        set([i]);
        return;
      }
      if (picked[0] === i) return;
      count(turns + 1);
      if (items[i] === used[0]) {
        let next = [...done, picked[0], i];
        save(next);
        set([]);
        if (next.length === items.length) win(turns + 1 + ' turns');
      } else {
        set([...picked, i]);
        say('Try another pair.');
      }
      return;
    }
    if (picked.includes(i)) {
      set(
        sets ? picked.filter(v => v !== i) : picked.slice(0, picked.indexOf(i)),
      );
      return;
    }
    const next = [...picked, i];
    if (sets) {
      if (next.length === 4) {
        const group = p.groups.find(g => next.every(v => g.includes(items[v])));
        if (!group) {
          say('Try another group of four.');
          set([]);
          return;
        }
        save([...done, ...next]);
        say(group[0] + ' found!');
        set([]);
        if (done.length === 8) win(p.groups.map(g => g[0]).join(' · '));
      } else set(next);
      return;
    }
    const valid = (a, b) =>
      link
        ? a.slice(-1) === b[0]
        : [...a].filter((v, j) => v !== b[j]).length === 1;
    if (!valid(used[used.length - 1] || route[0], items[i])) {
      say('That word does not connect.');
      return;
    }
    set(next);
    if (next.length === items.length) {
      if (valid(items[i], route[route.length - 1]))
        win([route[0], ...used, items[i], route[route.length - 1]].join(' → '));
      else say('The last link does not fit. Undo a step.');
    }
  }
  return (
    <>
      <Label>
        {pair
          ? 'Flip two tiles at a time to find matching words.'
          : sets
          ? 'Select four words that share a theme. Find three groups.'
          : link
          ? 'Each word starts with the previous word’s last letter. Use every word.'
          : 'Use every word to reach the goal. Change one letter at a time.'}
      </Label>
      <View style={s.panel}>
        {route.length > 0 ? (
          <Label>
            {[
              route[0],
              ...used,
              ...Array(items.length - picked.length).fill('___'),
              route[route.length - 1],
            ].join(' → ')}
          </Label>
        ) : (
          <Label>
            {pair
              ? done.length / 2 + ' / 6 pairs · ' + turns + ' turns'
              : done.length / 4 + ' / 3 groups'}
          </Label>
        )}
        <View style={s.row}>
          {items.map((word, i) => {
            const chosen = picked.includes(i),
              solved = done.includes(i);
            return (
              <Key
                key={i}
                style={{
                  width: route.length ? '46%' : '47%',
                  paddingHorizontal: 2,
                }}
                label={
                  'Tile ' +
                  (i + 1) +
                  ', ' +
                  (pair && !chosen && !solved ? 'hidden' : word) +
                  (chosen ? ', selected' : '')
                }
                disabled={solved}
                bg={solved ? mint : chosen ? gold : lilac}
                onPress={() => tap(i)}
              >
                {pair && !chosen && !solved ? '?' : word}
              </Key>
            );
          })}
        </View>
        <View style={s.row}>
          <Key
            onPress={() => {
              set(picked.slice(0, -1));
              say('');
            }}
          >
            Undo
          </Key>
          <Key
            bg={gold}
            onPress={() =>
              say(
                sets
                  ? p.groups.find(g => !done.some(i => g.includes(items[i])))[0]
                  : pair
                  ? 'Match tiles ' +
                    items
                      .map((w, i) =>
                        w === items.find((_, j) => !done.includes(j))
                          ? i + 1
                          : null,
                      )
                      .filter(Boolean)
                      .join(' & ')
                  : route.join(' → '),
              )
            }
          >
            Hint
          </Key>
        </View>
        <Label>{note}</Label>
      </View>
    </>
  );
}

const instructions = {
  number: 'A is 1, B is 2 and Z is 26. Decode the numbers.',
  phone:
    'Each digit stands for a group of letters. Use the theme to find the word.',
  mirror:
    'Swap the first and last letters of the alphabet, then the second and second-last, and so on.',
  morse: 'Decode each group of dots and dashes. Open the key for help.',
  hidden:
    'Tap the first letter of the hidden word. It crosses a space. Ignore spaces.',
  prune: 'Tap three extra letters to cross them out. Keep the others in order.',
  weave:
    'Take the next letter from either strand. Alternate strands to build the word.',
  vowels: 'Fill the blanks from left to right using vowels.',
  guess: 'Pick letters to uncover the word before six misses.',
  opposite: 'Which word means the opposite?',
  similar: 'Which word has a similar meaning?',
  rhyme: 'Which word rhymes with this one?',
  join: 'Which ending makes the mystery compound word?',
};
function Puzzle({ id, p, win, lose }) {
  const [picks, set] = useState([]),
    [message, say] = useState(''),
    [help, show] = useState(false),
    [wrong, miss] = useState([]);
  const { items, answer } = p;
  const removed = id === 'prune',
    weave = id === 'weave',
    vowels = id === 'vowels',
    guess = id === 'guess',
    hidden = id === 'hidden',
    quiz = !!p.prompt;
  const used = row => picks.filter(n => n === row).length;
  const word = removed
    ? items.filter((_, i) => !picks.includes(i)).join('')
    : weave
    ? picks
        .map(
          (v, i) => p.strands[v][picks.slice(0, i).filter(n => n === v).length],
        )
        .join('')
    : vowels || guess
    ? picks.join('')
    : picks.map(i => p.rack[i]).join('');
  const mask = () => {
    let i = 0;
    return [...answer]
      .map(l =>
        guess
          ? picks.includes(l)
            ? l
            : '_'
          : 'AEIOU'.includes(l)
          ? picks[i++] || '_'
          : l,
      )
      .join(' ');
  };
  const goal = vowels ? answer.replace(/[^AEIOU]/g, '') : answer;
  const result = id === 'join' ? p.prompt + answer : answer;
  function choose(i) {
    say('');
    if (quiz || hidden) {
      const v = hidden
        ? p.phrase.slice(i).replace(/ /g, '').slice(0, answer.length)
        : items[i];
      if (v === answer) win(result);
      else {
        miss([...wrong, i]);
        say('Try again.');
      }
      return;
    }
    if (guess) {
      const next = [...picks, i];
      set(next);
      if ([...answer].every(v => next.includes(v))) win(answer);
      else if (next.filter(v => !answer.includes(v)).length === 6) lose(answer);
      return;
    }
    if (removed && picks.includes(i)) {
      set(picks.filter(v => v !== i));
      return;
    }
    if (removed ? picks.length === 3 : word.length >= goal.length) return;
    const next = [...picks, i];
    set(next);
    const value = removed
      ? items.filter((_, j) => !next.includes(j)).join('')
      : word + (weave ? p.strands[i][used(i)] : vowels ? i : p.rack[i]);
    if (value === goal) win(answer);
    else if (removed ? next.length === 3 : value.length === goal.length)
      say('Try a different order. Undo or clear to retry.');
  }
  const letters = guess
    ? [...alphabet]
    : vowels
    ? [...'AEIOU']
    : hidden
    ? [...p.phrase]
    : quiz || removed
    ? items
    : p.rack;
  const code = !quiz && !removed && !weave && !vowels && !guess && !hidden;
  const hint = () => {
    if (id === 'odd') return 'Look for the one outside ' + p.hint;
    if (guess) return 'Try ' + [...answer].find(c => !picks.includes(c));
    if (hidden)
      return 'Starts with ' + answer[0] + ' · ' + answer.length + ' letters';
    if (removed)
      return (
        'Remove ' +
        items.find((v, i) => !answer.includes(v) && !picks.includes(i))
      );
    if (quiz)
      return id === 'spell'
        ? 'Starts with ' +
            answer.slice(0, 3) +
            ' · ' +
            answer.length +
            ' letters'
        : 'Starts with ' + answer[0] + ' · ' + answer.length + ' letters';
    if (!goal.startsWith(word))
      return 'Undo back to ' + goal.slice(0, 1) + ' or clear.';
    return 'Next letter · ' + goal[word.length];
  };
  return (
    <>
      <Label>
        {instructions[id] ||
          (id === 'shift'
            ? 'Move each letter back ' + p.shift + ' places. Wrap from A to Z.'
            : p.prompt)}
      </Label>
      <View style={s.panel}>
        {p.theme && (
          <Label>
            {p.theme} · {answer.length} letters
          </Label>
        )}
        {quiz && !['spell', 'odd'].includes(id) && (
          <Label big>
            {p.prompt}
            {id === 'join' ? ' + …' : ''}
          </Label>
        )}
        {code && (
          <>
            <Label big>{p.code}</Label>
            <Key onPress={() => show(!help)}>
              {help ? 'Hide key' : 'Show key'}
            </Key>
            {help && (
              <Text selectable style={s.text}>
                {[...alphabet]
                  .map(l => encode(id, l, p.shift) + '=' + l)
                  .join('   ')}
              </Text>
            )}
          </>
        )}
        {p.clue && <Label>{p.clue}</Label>}
        {hidden && <Label>{answer.length} letters</Label>}
        {guess && (
          <Label>
            {6 - picks.filter(c => !answer.includes(c)).length} misses left
          </Label>
        )}
        {!quiz && !hidden && (
          <Label big>
            {vowels || guess ? mask() : word || '_ '.repeat(answer.length)}
          </Label>
        )}
        {weave ? (
          p.strands.map((strand, i) => (
            <Key
              key={i}
              label={'Strand ' + (i + 1)}
              disabled={used(i) === strand.length}
              bg={i ? gold : lilac}
              onPress={() => choose(i)}
            >
              {strand.slice(used(i)).join(' · ') || '✓'}
            </Key>
          ))
        ) : (
          <View style={s.row}>
            {letters.map((v, i) => {
              const token = guess || vowels ? v : i,
                usedTile = picks.includes(token) && !vowels;
              if (v === ' ') return <View key={i} style={{ width: 9 }} />;
              const bg = wrong.includes(i)
                ? rose
                : usedTile
                ? guess && answer.includes(v)
                  ? mint
                  : removed || guess
                  ? rose
                  : '#ebeaf1'
                : lilac;
              return (
                <Key
                  key={i}
                  style={quiz ? { width: '100%' } : null}
                  label={quiz ? v : v + ' ' + (i + 1)}
                  bg={bg}
                  disabled={wrong.includes(i) || (usedTile && !removed)}
                  onPress={() => choose(token)}
                >
                  {usedTile && removed ? '×' : usedTile && code ? '·' : v}
                </Key>
              );
            })}
          </View>
        )}
        <View style={s.row}>
          {!quiz && !hidden && !guess && (
            <>
              <Key
                onPress={() => {
                  set(picks.slice(0, -1));
                  say('');
                }}
              >
                Undo
              </Key>
              <Key
                onPress={() => {
                  set([]);
                  say('');
                }}
              >
                Clear
              </Key>
            </>
          )}
          <Key bg={gold} onPress={() => say(hint())}>
            Hint
          </Key>
        </View>
        <Text accessibilityLiveRegion="polite" style={s.text}>
          {message}
        </Text>
      </View>
    </>
  );
}

export default function Play({
  game,
  index,
  next,
  offset = 0,
  score,
  record,
  lock,
}) {
  const [id, title] = game;
  const [p] = useState(() => makeRound(id, index + offset));
  const [start, setStart] = useState(Date.now);
  const [finish, end] = useState(null);
  const [attempt, restart] = useState(0);
  function complete(answer, won) {
    const time = Date.now();
    const seconds = Math.max(1, Math.ceil((time - start) / 1000));
    end({ answer, time, won, seconds });
    record?.(seconds, won);
  }
  const win = answer => complete(answer, true);
  const lose = answer => complete(answer, false);
  const Component = ['trail', 'hunt'].includes(id)
    ? Trails
    : ['ladder', 'sets', 'pairs', 'chain'].includes(id)
    ? Board
    : Puzzle;
  return (
    <View style={{ gap: 16 }}>
      <View style={[s.row, { justifyContent: 'space-between' }]}>
        <Label>Round {index + 1}</Label>
        <Time key={attempt} start={start} end={finish?.time} />
      </View>
      {finish ? (
        <Reveal>
          <View
            style={[
              s.panel,
              {
                backgroundColor: finish.won ? mint : gold,
                paddingVertical: 32,
              },
            ]}
          >
            <Label big>{finish.won ? 'Solved!' : 'Round over'}</Label>
            <Label>{finish.answer}</Label>
            {score && (
              <View style={[s.panel, { gap: 4 }]}>
                <Label>
                  Session · {score.wins} / {score.played} solved
                </Label>
                {score.wins > 0 && <Label>Best time · {score.best}s</Label>}
              </View>
            )}
            <Key bg={ink} onPress={next}>
              Next round
            </Key>
            {finish.won && (
              <Key
                bg={paper}
                onPress={() =>
                  Share.share({
                    message:
                      'I solved ' +
                      title +
                      ' in ' +
                      finish.seconds +
                      ' seconds on LazyPie!',
                  }).catch(() => {})
                }
              >
                Share result
              </Key>
            )}
          </View>
        </Reveal>
      ) : (
        <>
          <Component
            key={attempt}
            {...{ id, p, win, lose, lock }}
            hunt={id === 'hunt'}
          />
          <Key
            bg={paper}
            onPress={() => {
              setStart(Date.now());
              restart(attempt + 1);
            }}
          >
            Reset board
          </Key>
        </>
      )}
    </View>
  );
}

function shuffle(input) {
  const a = [...input];
  for (let i = a.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1));
    [a[i], a[j]] = [a[j], a[i]];
  }
  return a;
}
const lines = ['012', '345', '678', '036', '147', '258', '048', '246'];
function winner(a) {
  return lines.find(l => a[l[0]] && [...l].every(i => a[i] === a[l[0]]));
}
function bot(a) {
  for (const mark of ['O', 'X'])
    for (let i = 0; i < 9; i++) {
      if (a[i]) continue;
      const b = a.slice();
      b[i] = mark;
      if (winner(b)) return i;
    }
  return [4, 0, 2, 6, 8, 1, 3, 5, 7].find(i => !a[i]);
}
function sudoku() {
  const p =
    '530070000600195000098000060800060003400803001700020006060000280000419005000080079';
  const s =
    '534678912672195348198342567859761423426853791713924856961537284287419635345286179';
  const digits = [0, ...shuffle('123456789').map(Number)];
  const order = () =>
    shuffle([0, 1, 2]).flatMap(i => shuffle([0, 1, 2]).map(j => 3 * i + j));
  const rows = order(),
    cols = order();
  return [p, s].map(str =>
    rows.flatMap(r => cols.map(c => digits[str[r * 9 + c]])),
  );
}
const near = (a, b) =>
  Math.abs((a % 3) - (b % 3)) +
    Math.abs(Math.floor(a / 3) - Math.floor(b / 3)) ===
  1;
function slide() {
  const a = [1, 2, 3, 4, 5, 6, 7, 8, 0];
  let last = -1;
  for (let i = 0; i < 75; i++) {
    const z = a.indexOf(0),
      j = shuffle(a.map((_, k) => k).filter(k => near(k, z) && last !== k))[0];
    a[z] = a[j];
    a[j] = 0;
    last = z;
  }
  return a;
}
const snackNames = {
  '🍉': 'Melon',
  '🌶️': 'Chili',
  '🥭': 'Mango',
  '🍩': 'Donut',
  '🍒': 'Cherries',
  '🥝': 'Kiwi',
  '🥨': 'Pretzel',
  '🍋': 'Lemon',
};
function memoryDeck() {
  const snacks = Object.keys(snackNames);
  return shuffle([...snacks, ...snacks]);
}
module.exports = {
  snackNames,
  memoryDeck,
  shuffle,
  winner,
  bot,
  sudoku,
  near,
  slide,
};

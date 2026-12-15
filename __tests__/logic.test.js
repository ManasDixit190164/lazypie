const { sudoku, slide, near, winner, bot } = require('../logic');
test('computer blocks and wins', () => {
  expect(bot(['X', 'X', '', '', 'O', '', '', '', ''])).toBe(2);
  expect(bot(['X', 'X', '', 'O', 'O', '', '', '', ''])).toBe(5);
  expect(winner('X   X   X')).toBe('048');
});
test('boards are solvable', () => {
  for (let n = 0; n < 100; n++) {
    const [p, s] = sudoku();
    expect(p.every((v, i) => !v || s[i] === v)).toBe(true);
    for (let j = 0; j < 9; j++) {
      for (const group of [
        s.slice(j * 9, j * 9 + 9),
        s.filter((_, i) => i % 9 === j),
        s.filter(
          (_, i) => Math.floor(i / 27) * 3 + Math.floor((i % 9) / 3) === j,
        ),
      ])
        expect(group.sort().join('')).toBe('123456789');
    }
    const a = slide().filter(Boolean);
    expect(
      a.reduce(
        (sum, v, i) => sum + a.slice(i + 1).filter(x => x < v).length,
        0,
      ) % 2,
    ).toBe(0);
    expect(a.sort().join('')).toBe('12345678');
  }
  expect(near(2, 3)).toBe(false);
});
test('a deck contains two complete copies of each snack', () => {
  const deck = require('../logic').memoryDeck();
  expect(deck).toHaveLength(16);
  for (const snack of ['🍉', '🌶️', '🥭', '🍩', '🍒', '🥝', '🥨', '🍋'])
    expect(deck.filter(card => card === snack)).toHaveLength(2);
});

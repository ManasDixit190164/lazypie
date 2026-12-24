import React from 'react';
import Renderer, { act } from 'react-test-renderer';
import Play from '../words/Play';
import {
  catalog,
  makeRound,
  lexicon,
  adjacent,
  alphabet,
} from '../words/rules';
import App from '../App';
jest.mock(
  'react-native-safe-area-context',
  () => require('react-native-safe-area-context/jest/mock').default,
);

test('all word boards have valid non-overlapping paths', () => {
  expect(catalog).toHaveLength(22);
  expect(new Set(catalog.map(g => g[0])).size).toBe(22);
  for (let i = 0; i < lexicon.length * 8; i++) {
    for (const id of ['trail', 'hunt']) {
      const { cells, words, paths } = makeRound(id, i);
      expect(new Set(paths.flat()).size).toBe(15);
      expect(words.slice().sort()).toEqual(
        lexicon[i % lexicon.length].words.slice().sort(),
      );
      if (id === 'trail') expect(cells.filter(Boolean)).toHaveLength(15);
      paths.forEach((a, j) => {
        expect(a.map(k => cells[k]).join('')).toBe(words[j]);
        for (let k = 1; k < a.length; k++)
          expect(
            id === 'trail'
              ? adjacent(a[k - 1], a[k])
              : a[k] - a[k - 1] === a[1] - a[0],
          ).toBe(true);
      });
    }
  }
});
test('all authored links, clues and racks can be solved', () => {
  for (let i = 0; i < 72; i++) {
    for (const [id] of catalog) {
      const p = makeRound(id, i);
      if (p.route)
        p.route.slice(1).forEach((w, j) => {
          const prev = p.route[j];
          expect(
            id === 'chain'
              ? prev.slice(-1) === w[0]
              : [...prev].filter((c, k) => c !== w[k]).length === 1,
          ).toBe(true);
        });
      if (id === 'hidden')
        expect(p.phrase.replace(/ /g, '')).toContain(p.answer);
      if (p.prompt) expect(p.items.filter(w => w === p.answer)).toHaveLength(1);
      if (p.rack) {
        expect(p.items.filter(c => p.answer.includes(c)).join('')).toBe(
          p.answer,
        );
        expect(p.code).not.toContain('undefined');
        expect(p.answer).toMatch(/[AEIOU]/);
      }
    }
  }
});
test.each(catalog.map(g => [g[0], g]))(
  '%s can be reset, solved and advanced',
  async (id, game) => {
    const next = jest.fn(),
      record = jest.fn();
    let tree;
    await act(async () => {
      tree = Renderer.create(
        <Play record={record} game={game} index={0} next={next} />,
      );
    });
    const tap = async label => {
      const btn = tree.root
        .findAll(
          n =>
            typeof n.props.onPress === 'function' &&
            !!n.props.accessibilityRole,
        )
        .find(n =>
          typeof label === 'string'
            ? n.props.accessibilityLabel === label
            : label.test(n.props.accessibilityLabel),
        );
      expect(btn).toBeDefined();
      expect(btn.props.disabled).toBeFalsy();
      await act(async () => {
        btn.props.onPress();
      });
    };
    try {
      await tap('Hint');
      await tap('Reset board');
      const p = tree.root.find(n => n.props.p && n.props.id === id).props.p;
      const tile = i => tap(new RegExp('^Tile ' + (i + 1) + ','));
      if (p.paths) {
        for (const path of p.paths) for (const i of path) await tile(i);
      } else if (p.route) {
        for (const w of p.route.slice(1, -1)) await tile(p.items.indexOf(w));
      } else if (p.groups) {
        for (const g of p.groups)
          for (const w of g.slice(1)) await tile(p.items.indexOf(w));
      } else if (id === 'pairs') {
        for (const w of new Set(p.items)) {
          await tile(p.items.indexOf(w));
          await tile(p.items.lastIndexOf(w));
        }
      } else if (p.prompt) await tap(p.answer);
      else if (id === 'hidden') {
        const i = p.phrase.indexOf(' ');
        const start = p.phrase.replace(/ /g, '').indexOf(p.answer);
        expect(start).toBeLessThan(i);
        await tap(p.answer[0] + ' ' + (start + 1));
      } else if (id === 'weave') {
        for (let i = 0; i < p.answer.length; i++)
          await tap('Strand ' + ((i % 2) + 1));
      } else if (id === 'prune') {
        for (const [i, c] of p.items.entries())
          if (!p.answer.includes(c)) await tap(c + ' ' + (i + 1));
      } else if (id === 'vowels' || id === 'guess') {
        const keys = id === 'guess' ? alphabet : 'AEIOU';
        for (const c of id === 'guess'
          ? new Set(p.answer)
          : p.answer.replace(/[^AEIOU]/g, ''))
          await tap(c + ' ' + (keys.indexOf(c) + 1));
      } else {
        const rack = [...p.rack];
        for (const c of p.answer) {
          const i = rack.indexOf(c);
          await tap(c + ' ' + (i + 1));
          rack[i] = '';
        }
      }
      expect(record).toHaveBeenCalledTimes(1);
      expect(record).toHaveBeenCalledWith(expect.any(Number), true);
      await tap('Next round');
      expect(next).toHaveBeenCalledTimes(1);
    } finally {
      await act(async () => tree.unmount());
    }
  },
);
test('word library opens all games and returns to the same category', async () => {
  let tree;
  await act(async () => {
    tree = Renderer.create(<App />);
  });
  const press = async match => {
    const n = tree.root
      .findAll(
        n =>
          typeof n.props.onPress === 'function' && !!n.props.accessibilityRole,
      )
      .find(n => match(n.props));
    expect(n).toBeDefined();
    await act(async () => n.props.onPress());
  };
  try {
    await press(p => p.accessibilityLabel === 'Word Games');
    for (let i = 0; i < 4; i++) {
      const tabs = tree.root
        .findAll(
          n =>
            typeof n.props.onPress === 'function' &&
            !!n.props.accessibilityRole,
        )
        .filter(n => n.props.accessibilityRole === 'tab');
      await act(async () => tabs[i].props.onPress());
      const labels = tree.root
        .findAll(
          n =>
            typeof n.props.onPress === 'function' &&
            !!n.props.accessibilityRole,
        )
        .map(n => n.props.accessibilityLabel)
        .filter(name => catalog.some(g => g[1] === name));
      expect(labels.length).toBe(i === 3 ? 7 : 6);
      for (const name of labels) {
        await press(p => p.accessibilityLabel === name);
        expect(tree.root.findByType(Play).props.game[1]).toBe(name);
        await act(async () =>
          tree.root.findAll(n => n.type.name === 'Button')[0].props.onPress(),
        );
      }
    }
    await press(p => p.accessibilityLabel === 'Back to games');
  } finally {
    await act(async () => tree.unmount());
  }
});

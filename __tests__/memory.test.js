import React from 'react';
import Renderer, { act } from 'react-test-renderer';
import App from '../App';
import { snackNames } from '../logic';
jest.mock(
  'react-native-safe-area-context',
  () => require('react-native-safe-area-context/jest/mock').default,
);
jest.mock('../logic', () => {
  const rules = jest.requireActual('../logic');
  const symbols = Object.keys(rules.snackNames);
  return { ...rules, memoryDeck: () => [...symbols, ...symbols] };
});
test('Memory Match hides misses, names every snack, wins once at eight pairs and resets', async () => {
  jest.useFakeTimers();
  let tree;
  try {
    await act(async () => {
      tree = Renderer.create(<App />);
    });
    const buttons = () =>
      tree.root.findAll(
        n => n.type.name === 'Button' || n.type.name === 'GameCard',
      );
    const press = async i => {
      await act(() => {
        buttons()[i].props.onPress();
      });
    };
    const card = i => press(i + 2);
    const score = () =>
      tree.root.find(
        n =>
          n.props.accessibilityLiveRegion === 'polite' &&
          typeof n.type === 'string',
      ).props.accessibilityLabel;
    await press(3);
    expect(buttons()).toHaveLength(18);
    expect(score()).toBe('0 / 8 pairs · 0 turns');
    await card(0);
    await card(0);
    await card(1);
    await card(2);
    expect(score()).toBe('0 / 8 pairs · 1 turn');
    await act(() => {
      jest.advanceTimersByTime(751);
    });
    for (const button of buttons().slice(2))
      expect(button.props.label).toMatch(/face down$/);
    for (const [i, name] of Object.values(snackNames).entries()) {
      await card(i);
      expect(buttons()[i + 2].props.label).toBe(
        'Cell ' + (i + 1) + ', ' + name + ', face up',
      );
      expect(
        buttons()[i + 2].findAll(n => n.props.children === name).length,
      ).toBeGreaterThan(0);
      await card(i + 8);
      expect(buttons()[i + 2].props.label).toContain(name + ', matched');
      expect(score()).toBe(
        (i === 7 ? 'All matched! ' : '') +
          (i + 1) +
          ' / 8 pairs · ' +
          (i + 2) +
          ' turns',
      );
    }
    await card(0);
    expect(score()).toBe('All matched! 8 / 8 pairs · 9 turns');
    await press(1);
    expect(score()).toBe('0 / 8 pairs · 0 turns');
  } finally {
    await act(() => tree?.unmount());
    jest.useRealTimers();
  }
});

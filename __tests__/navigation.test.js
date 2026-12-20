import React from 'react';
import Renderer, { act } from 'react-test-renderer';
import App from '../App';
jest.mock(
  'react-native-safe-area-context',
  () => require('react-native-safe-area-context/jest/mock').default,
);
test('launch, play, restart and exit every game', async () => {
  let tree;
  await act(async () => {
    tree = Renderer.create(<App />);
  });
  const buttons = () =>
    tree.root.findAll(
      node => node.type.name === 'Button' || node.type.name === 'GameCard',
    );
  const tap = async i => {
    await act(() => {
      buttons()[i].props.onPress();
    });
  };
  for (let game = 0; game < 5; game++) {
    expect(buttons()).toHaveLength(5);
    await tap(game);
    expect(buttons().length).toBeGreaterThan(8);
    await tap(
      game === 1 ? 4 : game === 2 ? 84 : game === 0 ? buttons().length - 1 : 2,
    );
    await tap(1);
    await tap(0);
  }
  await act(() => tree.unmount());
});

test('Settings keeps privacy off the game list and returns to the five cards', async () => {
  const { Alert, AccessibilityInfo } = require('react-native');
  const alert = jest.spyOn(Alert, 'alert').mockImplementation(() => {});
  const pref = jest
    .spyOn(AccessibilityInfo, 'isReduceMotionEnabled')
    .mockResolvedValue(true);
  let tree;
  try {
    await act(async () => {
      tree = Renderer.create(<App />);
    });
    const find = label =>
      tree.root
        .findAllByProps({ accessibilityLabel: label })
        .find(n => n.props.onPress);
    const cards = () => tree.root.findAllByType(require('../Home').GameCard);
    expect(cards().map(n => n.props.title)).toEqual([
      'Daily Word',
      'Tic-Tac-Toe',
      'Sudoku',
      'Memory Match',
      'Slide Eight',
    ]);
    expect(find('Privacy policy')).toBeUndefined();
    await act(async () => find('Settings').props.onPress());
    expect(cards()).toHaveLength(0);
    await act(async () => find('Privacy policy').props.onPress());
    expect(alert).toHaveBeenCalledWith(
      'Privacy policy',
      expect.stringContaining('LazyPie works offline'),
    );
    await act(async () => find('Back to games').props.onPress());
    expect(cards()).toHaveLength(5);
  } finally {
    if (tree) await act(async () => tree.unmount());
    pref.mockRestore();
    alert.mockRestore();
  }
});

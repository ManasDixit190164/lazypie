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
  const buttons = () => tree.root.findAll(node => node.type.name === 'Button');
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

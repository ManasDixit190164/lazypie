import React from 'react';
import Renderer, { act } from 'react-test-renderer';
import { slide } from '../words/trace';
import { TraceBoard } from '../words/TraceBoard';
const cells = [...'ABCDEFGHIJKLMNOP'];
const point = (x, y) => ({ x: 47.5 + x * 100, y: 47.5 + y * 100 });
const swipe = (a, b, path = [], blocked = new Set()) =>
  slide(cells, path, blocked, point(...a), point(...b), 395);
test('fast drags, turns, backtracking, gaps and locked routes', () => {
  const row = swipe([0, 0], [3, 0]);
  expect(row).toEqual([0, 1, 2, 3]);
  const bent = swipe([3, 0], [3, 2], row);
  expect(bent).toEqual([0, 1, 2, 3, 7, 11]);
  expect(swipe([3, 2], [3, 0], bent)).toEqual(row);
  expect(swipe([0, 0], [3, 3])).toEqual([0]);
  expect(swipe([0, 0], [3, 0], [], new Set([1]))).toEqual([0]);
  expect(
    slide(['A', '', 'C', 'D'], [], new Set(), point(0, 0), point(3, 0), 395),
  ).toEqual([0]);
});
test('one stroke submits once, cancellation restores selection and unlocks scroll', async () => {
  const preview = jest.fn(),
    commit = jest.fn(),
    lock = jest.fn();
  let tree;
  await act(async () => {
    tree = Renderer.create(
      <TraceBoard {...{ cells, preview, commit, lock }} path={[]} found={[]} />,
    );
  });
  const board = tree.root.findByProps({ testID: 'trace-board' }).props;
  board.onLayout({ nativeEvent: { layout: { width: 395 } } });
  const e = (x, y) => ({
    nativeEvent: { locationX: point(x, y).x, locationY: point(x, y).y },
  });
  await act(async () => {
    board.onResponderGrant(e(0, 0));
    board.onResponderMove(e(2, 0));
    board.onResponderRelease(e(3, 0));
  });
  expect(commit).toHaveBeenCalledWith([0, 1, 2, 3]);
  await act(async () => {
    board.onResponderGrant(e(1, 1));
    board.onResponderTerminate();
  });
  expect(preview).toHaveBeenLastCalledWith([]);
  expect(lock).toHaveBeenLastCalledWith(false);
  expect(commit).toHaveBeenCalledTimes(1);
  await act(async () => tree.unmount());
});

test('a continuous stroke solves a hidden word on release', async () => {
  const Play = require('../words/Play').default;
  let tree;
  await act(async () => {
    tree = Renderer.create(
      <Play game={['trail', 'Letter Trails']} index={0} next={() => {}} />,
    );
  });
  try {
    const board = () => tree.root.findByProps({ testID: 'trace-board' }).props;
    const p = tree.root.find(n => n.props.p && n.props.id === 'trail').props.p;
    const route = p.paths[1];
    const event = i => ({
      nativeEvent: {
        locationX: point(i % 4, 0).x,
        locationY: point(0, Math.floor(i / 4)).y,
      },
    });
    board().onLayout({ nativeEvent: { layout: { width: 395 } } });
    await act(async () => board().onResponderGrant(event(route[0])));
    for (const i of route.slice(1, -1))
      await act(async () => board().onResponderMove(event(i)));
    expect(tree.root.findByType(TraceBoard).props.found).toEqual([]);
    await act(async () =>
      board().onResponderRelease(event(route[route.length - 1])),
    );
    expect(tree.root.findByType(TraceBoard).props.found).toEqual([route]);
  } finally {
    await act(async () => tree.unmount());
  }
});

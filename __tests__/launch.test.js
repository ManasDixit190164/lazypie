import React from 'react';
import { AccessibilityInfo, NativeModules } from 'react-native';
import Renderer, { act } from 'react-test-renderer';
import { Launch } from '../Motion';

test.each([true, false])(
  'intro respects reduced motion (%s) and can be skipped',
  async reduced => {
    const pref = jest
      .spyOn(AccessibilityInfo, 'isReduceMotionEnabled')
      .mockResolvedValue(reduced);
    let tree;
    try {
      await act(async () => {
        tree = Renderer.create(<Launch />);
      });
      const intro = () =>
        tree.root.findAllByProps({ accessibilityLabel: 'LazyPie, skip intro' });
      if (!reduced) await act(async () => intro()[0].props.onPress());
      expect(intro()).toHaveLength(0);
    } finally {
      if (tree) await act(async () => tree.unmount());
      pref.mockRestore();
    }
  },
);

test.each([true, false])('splash cue respects early skip (%s)', async early => {
  jest.useFakeTimers();
  const original = NativeModules.LazyPieFeedback;
  const sound = { splash: jest.fn(), stopSplash: jest.fn() };
  NativeModules.LazyPieFeedback = sound;
  const pref = jest
    .spyOn(AccessibilityInfo, 'isReduceMotionEnabled')
    .mockResolvedValue(false);
  let tree;
  try {
    await act(async () => {
      tree = Renderer.create(<Launch />);
    });
    const skip = () =>
      tree.root
        .findAllByProps({ accessibilityLabel: 'LazyPie, skip intro' })[0]
        .props.onPress();
    if (early) await act(async () => skip());
    await act(async () => {
      jest.advanceTimersByTime(300);
    });
    expect(sound.splash).toHaveBeenCalledTimes(early ? 0 : 1);
    if (!early) {
      await act(async () => tree.unmount());
      tree = null;
    }
    expect(sound.stopSplash).toHaveBeenCalled();
  } finally {
    if (tree) await act(async () => tree.unmount());
    NativeModules.LazyPieFeedback = original;
    pref.mockRestore();
    jest.useRealTimers();
  }
});

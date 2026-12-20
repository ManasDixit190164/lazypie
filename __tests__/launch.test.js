import React from 'react';
import { AccessibilityInfo } from 'react-native';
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

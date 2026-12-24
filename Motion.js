import React, {
  useEffect,
  useRef,
  useState,
  createContext,
  useContext,
} from 'react';
import {
  AccessibilityInfo,
  NativeModules,
  Animated,
  Easing,
  Pressable,
  Text,
  View,
  StatusBar,
} from 'react-native';

const Motion = createContext(false);
const palette = ['#ff9863', '#8be0bf', '#c2abff', '#ffda72', '#ffaac5'];
const center = { alignItems: 'center', justifyContent: 'center' };
export function Launch({ children }) {
  const [reduced, setReduced] = useState(null);
  const [done, finish] = useState(false);
  const t = useRef(new Animated.Value(0)).current;
  useEffect(() => {
    let live = true;
    const update = value => {
      if (live) {
        setReduced(value);
        if (value) finish(true);
      }
    };
    const sub = AccessibilityInfo.addEventListener(
      'reduceMotionChanged',
      update,
    );
    AccessibilityInfo.isReduceMotionEnabled().then(update, () => update(true));
    const fallback = setTimeout(() => finish(true), 2000);
    return () => {
      live = false;
      sub.remove();
      clearTimeout(fallback);
    };
  }, []);
  useEffect(() => {
    if (reduced !== false || done) return;
    const anim = Animated.timing(t, {
      toValue: 1,
      duration: 1250,
      easing: Easing.linear,
      useNativeDriver: true,
    });
    const sound = NativeModules.LazyPieFeedback;
    const cue = setTimeout(() => sound?.splash?.(), 260);
    anim.start(({ finished }) => {
      if (finished) finish(true);
    });
    return () => {
      clearTimeout(cue);
      sound?.stopSplash?.();
      anim.stop();
    };
  }, [t, reduced, done]);
  const tween = (inputRange, outputRange) =>
    t.interpolate({ inputRange, outputRange, extrapolate: 'clamp' });
  return (
    <Motion.Provider value={done && reduced === false}>
      <View
        style={{ flex: 1 }}
        accessibilityElementsHidden={!done}
        importantForAccessibility={done ? 'auto' : 'no-hide-descendants'}
      >
        {children}
      </View>
      {!done && (
        <Animated.View
          style={{
            position: 'absolute',
            inset: 0,
            backgroundColor: '#26223e',
            opacity: tween([0.84, 1], [1, 0]),
          }}
        >
          <StatusBar barStyle="light-content" />
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="LazyPie, skip intro"
            onPress={() => finish(true)}
            style={{ flex: 1, ...center }}
          >
            <View style={{ ...center, width: 180, height: 180 }}>
              <Animated.Image
                source={require('./pie.png')}
                style={{
                  width: 166,
                  height: 166,
                  transform: [
                    {
                      scale: tween(
                        [0, 0.3, 0.43, 0.7, 0.85, 1],
                        [0.55, 1.12, 0.96, 1, 1.05, 0.86],
                      ),
                    },
                    {
                      rotate: tween(
                        [0, 0.32, 0.5, 0.76],
                        ['-40deg', '10deg', '-4deg', '0deg'],
                      ),
                    },
                  ],
                }}
              />
              {Array.from({ length: 15 }, (_, i) => {
                const radius = 95 + (i % 3) * 18;
                const a = (i * 2 * Math.PI) / 15;
                const start = 0.15 + (i % 3) * 0.04;
                return (
                  <Animated.View
                    key={i}
                    style={{
                      position: 'absolute',
                      width: 9,
                      height: i % 2 ? 20 : 9,
                      borderRadius: i % 2 ? 2 : 6,
                      backgroundColor: palette[i % 5],
                      opacity: tween(
                        [start, start + 0.1, 0.55, 0.8],
                        [0, 1, 1, 0],
                      ),
                      transform: [
                        {
                          translateX: tween(
                            [start, 0.8],
                            [0, radius * Math.cos(a)],
                          ),
                        },
                        {
                          translateY: tween(
                            [start, 0.8],
                            [0, radius * Math.sin(a)],
                          ),
                        },
                        { rotate: tween([0, 1], ['0deg', i * 47 + 'deg']) },
                      ],
                    }}
                  />
                );
              })}
            </View>
            <Animated.View
              style={{
                ...center,
                opacity: tween([0.2, 0.44], [0, 1]),
                transform: [
                  { translateY: tween([0.2, 0.46, 0.55], [24, -4, 0]) },
                ],
              }}
            >
              <Text
                style={{
                  fontWeight: '900',
                  fontSize: 49,
                  letterSpacing: -2,
                  color: '#fff9ed',
                }}
              >
                Lazy<Text style={{ color: '#ffaac5' }}>Pie</Text>
              </Text>
              <Text
                style={{
                  color: '#8be0bf',
                  fontWeight: '800',
                  letterSpacing: 5,
                  fontSize: 13,
                }}
              >
                MINI GAMES
              </Text>
            </Animated.View>
          </Pressable>
        </Animated.View>
      )}
    </Motion.Provider>
  );
}
export function Reveal({ children, delay = 0 }) {
  const enabled = useContext(Motion);
  const p = useRef(new Animated.Value(enabled ? 0 : 1)).current;
  useEffect(() => {
    if (!enabled) {
      p.setValue(1);
      return;
    }
    p.setValue(0);
    const anim = Animated.timing(p, {
      toValue: 1,
      duration: 280,
      delay,
      easing: Easing.out(Easing.cubic),
      useNativeDriver: true,
    });
    anim.start();
    return () => anim.stop();
  }, [enabled, p, delay]);
  return (
    <Animated.View
      style={{
        opacity: p,
        transform: [
          {
            translateY: p.interpolate({
              inputRange: [0, 1],
              outputRange: [18, 0],
            }),
          },
        ],
      }}
    >
      {children}
    </Animated.View>
  );
}

export function useMotionEnabled() {
  return useContext(Motion);
}

// A single native clock drives the whole scene, without per-frame JS work.
export function useDrift(active) {
  const enabled = useMotionEnabled();
  const phase = useRef(new Animated.Value(0)).current;
  useEffect(() => {
    if (!enabled || !active) {
      phase.setValue(0);
      return;
    }
    const loop = Animated.loop(
      Animated.timing(phase, {
        toValue: 1,
        duration: 12000,
        easing: Easing.linear,
        isInteraction: false,
        useNativeDriver: true,
      }),
    );
    loop.start();
    return () => loop.stop();
  }, [phase, enabled, active]);
  return phase;
}
export function usePressScale() {
  const enabled = useMotionEnabled();
  const scale = useRef(new Animated.Value(1)).current;
  useEffect(() => {
    if (!enabled) scale.setValue(1);
    return () => scale.stopAnimation();
  }, [enabled, scale]);
  const spring = toValue => {
    if (enabled)
      Animated.spring(scale, {
        toValue,
        stiffness: 370,
        damping: 25,
        mass: 0.7,
        useNativeDriver: true,
      }).start();
  };
  return { scale, onPressIn: () => spring(0.972), onPressOut: () => spring(1) };
}

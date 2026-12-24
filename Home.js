import { Shelf, Library } from './words/Library';
import React, { useState, useEffect } from 'react';
import {
  View,
  Animated,
  Text,
  Pressable,
  ScrollView,
  StyleSheet,
  NativeModules,
  AppState,
  useWindowDimensions,
  Alert,
  Switch,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { Reveal, useDrift, usePressScale } from './Motion';
import { Arrow, Sliders, GameArt } from './GameArt';

const navy = '#20223e';
const themes = [
  ['#fff0e7', '#ffcfba', '#df6240'],
  ['#e4faf3', '#b8eee1', '#139687'],
  ['#f1ebff', '#dbcdff', '#8055cf'],
  ['#ffedf4', '#ffcadd', '#d44980'],
  ['#fff7dc', '#ffe2a5', '#db8517'],
];
const styles = StyleSheet.create({
  page: { flex: 1, backgroundColor: '#f8f7ff' },
  body: {
    width: '100%',
    maxWidth: 540,
    alignSelf: 'center',
    paddingHorizontal: 20,
    paddingBottom: 26,
    gap: 15,
  },
  row: { flexDirection: 'row', alignItems: 'center' },
  heading: {
    fontSize: 39,
    letterSpacing: -1.8,
    fontWeight: '800',
    color: navy,
  },
  subtitle: {
    fontSize: 12,
    letterSpacing: 3.4,
    color: '#666683',
    fontWeight: '600',
    marginTop: 3,
    marginLeft: 2,
  },
  glass: {
    backgroundColor: '#ffffffa8',
    borderWidth: 1,
    borderColor: '#ffffffcb',
    justifyContent: 'center',
    alignItems: 'center',
  },
  control: {
    width: 46,
    height: 46,
    borderRadius: 23,
    boxShadow: '0px 4px 14px #4532700d',
  },
  card: {
    borderRadius: 24,
    borderWidth: 1,
    borderColor: '#ffffffbe',
    boxShadow: '0px 6px 14px #49386610',
  },
  icon: { borderRadius: 17, width: 54, height: 54 },
  title: { color: navy, fontSize: 20, fontWeight: '700', letterSpacing: -0.55 },
  description: { color: '#4b4d66', fontSize: 13, marginTop: 4 },
  panel: { borderRadius: 24, padding: 20, gap: 14, alignItems: 'stretch' },
  info: { color: '#474966', fontSize: 16, lineHeight: 24 },
});

function Illustration({ id, color, phase, small }) {
  const offsets = Array.from(
    { length: 17 },
    (_, i) => Math.sin((i * Math.PI) / 4 + id * 1.3) * 3,
  );
  const y = phase.interpolate({
    inputRange: offsets.map((_, i) => i / 16),
    outputRange: offsets,
  });
  return (
    <Animated.View
      pointerEvents="none"
      style={{
        width: small ? 32 : 59,
        alignItems: 'center',
        opacity: 0.34,
        transform: [
          { translateY: y },
          { rotate: id % 2 ? '12deg' : '-12deg' },
          { scale: small ? 1.04 : 1.6 },
        ],
      }}
    >
      <GameArt illustration id={id} color={color} />
    </Animated.View>
  );
}

export function GameCard({
  id,
  title,
  description,
  phase,
  onPress,
  height,
  width,
  fontScale,
}) {
  const [start, end, accent] = themes[id];
  const { scale, onPressIn, onPressOut } = usePressScale();
  const compact = width < 390 || fontScale > 1.05;
  const tight = width < 355 || fontScale > 1.2;
  const inset = tight ? 8 : compact ? 13 : 16;
  return (
    <Reveal delay={id * 52}>
      <Animated.View
        style={[
          styles.card,
          {
            backgroundColor: start,
            backgroundImage:
              'linear-gradient(115deg, ' + start + ', ' + end + ')',
            transform: [{ scale }],
          },
        ]}
      >
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={title}
          accessibilityHint={description}
          onPressIn={onPressIn}
          onPressOut={onPressOut}
          onPress={onPress}
          style={[
            styles.row,
            {
              minHeight: height,
              paddingHorizontal: inset,
              paddingVertical: 14,
            },
          ]}
        >
          <View style={[styles.glass, styles.icon]}>
            <GameArt id={id} color={accent} />
          </View>
          <View style={{ flex: 1, marginLeft: inset }}>
            <Text style={[styles.title, width < 345 && { fontSize: 18 }]}>
              {title}
            </Text>
            <Text style={styles.description}>{description}</Text>
          </View>
          <Illustration
            id={id}
            color={accent}
            phase={phase}
            small={compact || tight}
          />
          <View
            style={[
              styles.glass,
              {
                width: 30,
                height: 30,
                borderRadius: 15,
                marginLeft: compact ? 5 : 9,
              },
            ]}
          >
            <Arrow />
          </View>
        </Pressable>
      </Animated.View>
    </Reveal>
  );
}

function Backdrop({ phase }) {
  const drift = phase.interpolate({
    inputRange: [0, 0.25, 0.5, 0.75, 1],
    outputRange: [0, 14, 0, -14, 0],
  });
  return (
    <Animated.View
      pointerEvents="none"
      style={{
        position: 'absolute',
        inset: -22,
        backgroundImage:
          'linear-gradient(155deg, #e7e0ff, #faf9ff 52%, #f0ecff)',
        transform: [{ translateX: drift }],
      }}
    >
      <View
        style={{
          position: 'absolute',
          width: 620,
          height: 520,
          right: '24%',
          top: -340,
          borderRadius: 310,
          backgroundColor: '#ffffff55',
          transform: [{ rotate: '-23deg' }],
        }}
      />
      <View
        style={{
          position: 'absolute',
          width: 620,
          height: 620,
          left: '48%',
          top: '50%',
          borderRadius: 310,
          backgroundColor: '#ddceff24',
          borderWidth: 1,
          borderColor: '#ffffff85',
        }}
      />
    </Animated.View>
  );
}
function Settings({ feedback, setFeedback, privacy }) {
  return (
    <Reveal>
      <View style={[styles.glass, styles.panel]}>
        {NativeModules.LazyPieFeedback && (
          <View style={[styles.row, { justifyContent: 'space-between' }]}>
            <Text style={[styles.info, { flex: 1 }]}>
              Touch feedback for this session
            </Text>
            <Switch
              accessibilityLabel="Touch feedback"
              value={feedback}
              onValueChange={setFeedback}
            />
          </View>
        )}
        <Text style={styles.info}>
          All five games work offline. No account, ads or tracking.
        </Text>
        <Text style={styles.info}>
          Leaving a game clears the round. Daily Word changes with your device
          date.
        </Text>
        <Pressable
          accessibilityRole="button"
          style={{ paddingVertical: 13 }}
          accessibilityLabel="Privacy policy"
          onPress={() => Alert.alert('Privacy policy', privacy)}
        >
          <Text style={{ fontSize: 17, fontWeight: '600', color: '#6142ab' }}>
            Privacy policy
          </Text>
        </Pressable>
      </View>
    </Reveal>
  );
}
export default function Home({
  library,
  category,
  select,
  games,
  go,
  settings,
  privacy,
  feedback,
  setFeedback,
}) {
  const { width, height, fontScale } = useWindowDimensions();
  const [active, setActive] = useState(AppState.currentState !== 'background');

  useEffect(() => {
    const sub = AppState.addEventListener('change', s =>
      setActive(s === 'active'),
    );
    return () => sub.remove();
  }, []);
  const phase = useDrift(active && !settings);
  const open = id => {
    if (feedback) NativeModules.LazyPieFeedback?.tap();
    go(id);
  };
  const cardHeight = Math.min(110, Math.max(100, (height - 255) / 5));
  return (
    <View style={styles.page}>
      <Backdrop phase={phase} />
      <SafeAreaView style={{ flex: 1 }}>
        <ScrollView
          key={settings ? 'settings' : library ? 'library' : 'games'}
          contentContainerStyle={[
            styles.body,
            { paddingTop: height < 740 ? 18 : 30 },
          ]}
          showsVerticalScrollIndicator={false}
        >
          <View
            style={[
              styles.row,
              {
                justifyContent: 'space-between',
                marginBottom: height < 740 ? 6 : 14,
              },
            ]}
          >
            <View style={{ flex: 1 }}>
              <Text accessibilityRole="header" style={styles.heading}>
                {settings ? 'Settings' : library ? 'Word Games' : 'LazyPie'}
                {!settings && !library && (
                  <Text style={{ color: '#865bdf' }}>.</Text>
                )}
              </Text>
              {!settings && !library && (
                <Text style={styles.subtitle}>MINI GAMES</Text>
              )}
            </View>
            <Pressable
              accessibilityRole="button"
              accessibilityLabel={
                settings || library ? 'Back to games' : 'Settings'
              }
              onPress={() => open(settings || library ? -1 : -2)}
              style={({ pressed }) => [
                styles.glass,
                styles.control,
                { opacity: pressed ? 0.7 : 1 },
              ]}
            >
              {settings || library ? <Arrow back /> : <Sliders />}
            </Pressable>
          </View>
          {settings ? (
            <Settings {...{ feedback, setFeedback, privacy }} />
          ) : library ? (
            <Library {...{ open, category, select }} />
          ) : (
            <>
              <Shelf open={open} />
              {games.map(([title, description], id) => (
                <GameCard
                  key={title}
                  {...{ title, description, id, phase, width, fontScale }}
                  height={cardHeight}
                  onPress={() => open(id)}
                />
              ))}
            </>
          )}
        </ScrollView>
      </SafeAreaView>
    </View>
  );
}

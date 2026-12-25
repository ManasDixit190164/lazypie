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

export function GameCard({ id, title, description, onPress }) {
  const [start, end, accent] = themes[id];
  const { scale, onPressIn, onPressOut } = usePressScale();
  return (
    <Reveal delay={id * 35}>
      <Animated.View
        style={[
          styles.card,
          {
            backgroundColor: start,
            backgroundImage:
              'linear-gradient(135deg, ' + start + ', ' + end + ')',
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
          style={{ padding: 14, minHeight: 139 }}
        >
          <View
            style={[
              styles.row,
              { justifyContent: 'space-between', marginBottom: 10 },
            ]}
          >
            <View
              style={[
                styles.glass,
                { height: 46, width: 46, borderRadius: 14 },
              ]}
            >
              <GameArt id={id} color={accent} />
            </View>
            <Arrow />
          </View>
          <Text style={[styles.title, { fontSize: 17 }]}>{title}</Text>
          <Text style={styles.description}>{description}</Text>
        </Pressable>
      </Animated.View>
    </Reveal>
  );
}

function FlightTile({ open }) {
  const { scale, onPressIn, onPressOut } = usePressScale();
  return (
    <Animated.View style={{ transform: [{ scale }] }}>
      <Pressable
        accessibilityRole="button"
        accessibilityLabel="Windward"
        onPressIn={onPressIn}
        onPressOut={onPressOut}
        onPress={open}
        style={[
          styles.card,
          {
            overflow: 'hidden',
            backgroundColor: '#194f83',
            backgroundImage:
              'linear-gradient(115deg, #15395c, #327ca8 65%, #93dce6)',
            padding: 21,
            minHeight: 158,
            justifyContent: 'center',
          },
        ]}
      >
        <View
          pointerEvents="none"
          style={{
            position: 'absolute',
            right: 18,
            top: 18,
            width: 105,
            height: 145,
          }}
        >
          <View
            style={{
              width: 74,
              height: 74,
              backgroundColor: '#ffedbe',
              borderRadius: 40,
              position: 'absolute',
              top: 4,
              right: 0,
            }}
          />
          <View
            style={{
              width: 1,
              height: 125,
              backgroundColor: '#ffffffaa',
              position: 'absolute',
              top: 49,
              left: 34,
              transform: [{ rotate: '23deg' }],
            }}
          />
          <View
            style={{
              width: 64,
              height: 64,
              backgroundColor: '#ff7655',
              position: 'absolute',
              right: 18,
              top: 26,
              transform: [{ rotate: '32deg' }],
              borderWidth: 1,
              borderColor: 'white',
            }}
          >
            <View
              style={{ width: 31, height: 31, backgroundColor: '#ffe599' }}
            />
            <View
              style={{
                width: 31,
                height: 31,
                backgroundColor: '#ffe599',
                alignSelf: 'flex-end',
              }}
            />
          </View>
        </View>
        <View style={{ paddingRight: 88 }}>
          <Text
            style={{
              letterSpacing: 2,
              fontSize: 11,
              fontWeight: '700',
              color: '#b5f1e9',
            }}
          >
            SIMULATION
          </Text>
          <Text
            style={{
              fontSize: 27,
              fontWeight: '800',
              letterSpacing: -1,
              color: 'white',
              marginVertical: 6,
            }}
          >
            Windward
          </Text>
          <Text style={{ fontSize: 14, color: 'white' }}>
            Kite battles & duels
          </Text>
        </View>
      </Pressable>
    </Animated.View>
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
          All games work offline. No account, ads or tracking.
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
  const { height, fontScale } = useWindowDimensions();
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
  const card = id => {
    const [title, description] = games[id];
    return (
      <View key={id} style={{ width: fontScale > 1.45 ? '100%' : '48%' }}>
        <GameCard {...{ title, description, id }} onPress={() => open(id)} />
      </View>
    );
  };
  const grid = {
    flexDirection: 'row',
    flexWrap: 'wrap',
    justifyContent: 'space-between',
    rowGap: 12,
  };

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
              {NativeModules.KiteFlight && (
                <FlightTile open={() => NativeModules.KiteFlight.launch()} />
              )}
              <Text accessibilityRole="header" style={styles.title}>
                Word puzzles
              </Text>
              <View style={grid}>
                {card(0)}
                <View style={{ width: fontScale > 1.45 ? '100%' : '48%' }}>
                  <Pressable
                    accessibilityRole="button"
                    accessibilityLabel="Letter Trails"
                    onPress={() => open(5)}
                    style={[
                      styles.card,
                      {
                        padding: 14,
                        minHeight: 139,
                        backgroundColor: '#b9eddf',
                      },
                    ]}
                  >
                    <View
                      style={[
                        styles.row,
                        { justifyContent: 'space-between', marginBottom: 10 },
                      ]}
                    >
                      <View
                        style={[
                          styles.glass,
                          { width: 46, height: 46, borderRadius: 14 },
                        ]}
                      >
                        <Text style={{ fontSize: 25, color: '#176f68' }}>
                          ↝
                        </Text>
                      </View>
                      <Arrow />
                    </View>
                    <Text style={[styles.title, { fontSize: 17 }]}>
                      Letter Trails
                    </Text>
                    <Text style={styles.description}>Slide to connect</Text>
                  </Pressable>
                </View>
              </View>
              <Shelf open={open} />
              <Text accessibilityRole="header" style={styles.title}>
                Logic & strategy
              </Text>
              <View style={grid}>
                {card(1)}
                {card(2)}
              </View>
              <Text accessibilityRole="header" style={styles.title}>
                Memory & movement
              </Text>
              <View style={grid}>
                {card(3)}
                {card(4)}
              </View>
            </>
          )}
        </ScrollView>
      </SafeAreaView>
    </View>
  );
}

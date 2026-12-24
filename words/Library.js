import React from 'react';
import { Text, View, Pressable, StyleSheet } from 'react-native';
import { groups, catalog } from './rules';
import { Reveal } from '../Motion';
import { Arrow } from '../GameArt';

const styles = StyleSheet.create({
  link: {
    borderRadius: 24,
    backgroundColor: '#343052',
    backgroundImage: 'linear-gradient(115deg, #393559, #57458a)',
    padding: 18,
    flexDirection: 'row',
    alignItems: 'center',
    gap: 14,
  },
  label: {
    fontSize: 20,
    fontWeight: '700',
    letterSpacing: -0.5,
    color: '#fff',
  },
  sub: { fontSize: 13, color: '#ece6ff', marginTop: 4 },
  circle: {
    width: 32,
    height: 32,
    borderRadius: 16,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: '#ffffffdd',
  },
  tabs: { flexDirection: 'row', flexWrap: 'wrap', gap: 5 },
  tab: { borderRadius: 17, paddingVertical: 12, paddingHorizontal: 10 },
  item: {
    padding: 15,
    borderRadius: 20,
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
    backgroundColor: '#ffffffd9',
    borderColor: 'white',
    borderWidth: 1,
  },
  badge: {
    width: 46,
    height: 46,
    borderRadius: 15,
    alignItems: 'center',
    justifyContent: 'center',
  },
  name: { fontSize: 18, fontWeight: '700', color: '#262641' },
  detail: { fontSize: 13, color: '#53536d', marginTop: 4 },
});
export function Shelf({ open, featured = false }) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={featured ? 'Letter Trails' : 'Word Games'}
      onPress={() => open(featured ? 5 : -3)}
      style={({ pressed }) => [styles.link, { opacity: pressed ? 0.8 : 1 }]}
    >
      <View
        style={{
          flexDirection: 'row',
          gap: 3,
          flexWrap: 'wrap',
          width: 47,
          transform: [{ rotate: '-8deg' }],
        }}
      >
        {[...(featured ? 'PATH' : 'WORD')].map((l, i) => (
          <View
            key={l}
            style={{
              backgroundColor: ['#fed2ba', '#b9eee3', '#dacbff', '#ffe0aa'][i],
              width: 22,
              height: 22,
              borderRadius: 5,
              alignItems: 'center',
              justifyContent: 'center',
            }}
          >
            <Text
              allowFontScaling={false}
              style={{ fontWeight: '800', color: '#332c55' }}
            >
              {l}
            </Text>
          </View>
        ))}
      </View>
      <View style={{ flex: 1 }}>
        <Text style={styles.label}>
          {featured ? 'Letter Trails' : 'All word games'}
        </Text>
        <Text style={styles.sub}>
          {featured
            ? 'Trace three words around a block'
            : catalog.length + ' games to explore'}
        </Text>
      </View>
      <View style={styles.circle}>
        <Arrow />
      </View>
    </Pressable>
  );
}
export function Library({ open, category, select }) {
  const [, color, list] = groups[category];
  return (
    <>
      <Shelf open={open} featured />
      <View style={styles.tabs}>
        {groups.map(([name], i) => (
          <Pressable
            key={name}
            accessibilityRole="tab"
            accessibilityState={{ selected: i === category }}
            style={[
              styles.tab,
              { backgroundColor: i === category ? '#ded4ff' : '#ffffffaa' },
            ]}
            onPress={() => select(i)}
          >
            <Text style={{ color: '#423665', fontWeight: '700', fontSize: 13 }}>
              {name}
            </Text>
          </Pressable>
        ))}
      </View>
      <Reveal key={category}>
        <View style={{ gap: 10 }}>
          {list.map(([key, name, detail], i) => (
            <Pressable
              key={key}
              accessibilityRole="button"
              accessibilityLabel={name}
              accessibilityHint={detail}
              onPress={() => open(5 + catalog.findIndex(g => g[0] === key))}
              style={({ pressed }) => [
                styles.item,
                { opacity: pressed ? 0.7 : 1 },
              ]}
            >
              <View style={[styles.badge, { backgroundColor: color }]}>
                <Text allowFontScaling={false} style={styles.name}>
                  {
                    [
                      ['A↗', 'A↑', '≡', 'Aa', 'A→'],
                      ['AE', '−3', 'AB', 'aA', '?'],
                      ['12', '+2', '•−', 'AZ', '23'],
                      ['↔', '≈', 'Aa', '+', '≠', '✓'],
                    ][category][i]
                  }
                </Text>
              </View>
              <View style={{ flex: 1 }}>
                <Text style={styles.name}>{name}</Text>
                <Text style={styles.detail}>{detail}</Text>
              </View>
              <Arrow />
            </Pressable>
          ))}
        </View>
      </Reveal>
    </>
  );
}

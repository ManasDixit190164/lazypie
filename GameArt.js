import React from 'react';
import { View, Text, StyleSheet } from 'react-native';

const styles = StyleSheet.create({
  piece: { position: 'absolute', borderWidth: 2.3, borderRadius: 5 },
  tile: {
    position: 'absolute',
    alignItems: 'center',
    justifyContent: 'center',
  },
});

// All artwork uses scalable native shapes and type in a 36-point space.
export function GameArt({ id, color, illustration = false }) {
  const line = { borderColor: color };
  const tiles = (values, step, side) =>
    values.map(
      (v, i) =>
        v !== null && (
          <View
            key={i}
            style={[
              styles.tile,
              {
                left: 1 + (i % side) * step,
                top: 1 + Math.floor(i / side) * step,
                width: step - 2,
                height: step - 2,
                borderRadius: step / 4,
                backgroundColor: color,
                opacity: v === '' ? 0.44 : 1,
              },
            ]}
          >
            {v !== '' && (
              <Text
                allowFontScaling={false}
                style={{
                  fontWeight: '800',
                  color: 'white',
                  fontSize: step * 0.67,
                  includeFontPadding: false,
                }}
              >
                {v}
              </Text>
            )}
          </View>
        ),
    );
  if (illustration && (id === 0 || id === 3)) {
    const symbols = id === 0 ? ['A', 'Z', 'B'] : ['◆', '◆'];
    const size = id === 0 ? 17 : 21;
    return (
      <View style={{ width: 36, height: 36 }}>
        {symbols.map((symbol, i) => (
          <View
            key={i}
            style={[
              styles.tile,
              {
                left: id === 0 ? [0, 18, 10][i] : i * 16,
                top: id === 0 ? [2, 0, 18][i] : i * 6,
                width: size,
                height: id === 0 ? size : 28,
                borderRadius: 4,
                backgroundColor: color,
                transform: [{ rotate: i === 0 ? '-12deg' : '13deg' }],
                borderWidth: 1,
                borderColor: 'white',
              },
            ]}
          >
            <Text
              allowFontScaling={false}
              style={{
                fontSize: 12,
                fontWeight: '800',
                color: 'white',
                includeFontPadding: false,
              }}
            >
              {symbol}
            </Text>
          </View>
        ))}
      </View>
    );
  }
  return (
    <View style={{ width: 36, height: 36 }}>
      {id === 0 && (
        <>
          <View
            style={[
              styles.piece,
              line,
              {
                width: 22,
                height: 25,
                left: 2,
                top: 3,
                transform: [{ rotate: '-12deg' }],
              },
            ]}
          />
          <View
            style={[
              styles.tile,
              {
                top: 9,
                left: 11,
                width: 23,
                height: 25,
                borderRadius: 5,
                backgroundColor: color,
                transform: [{ rotate: '9deg' }],
              },
            ]}
          >
            <Text
              allowFontScaling={false}
              style={{ fontSize: 18, fontWeight: '800', color: 'white' }}
            >
              A
            </Text>
          </View>
        </>
      )}
      {id === 1 && (
        <>
          {[12, 23].map(n => (
            <React.Fragment key={n}>
              <View
                style={{
                  position: 'absolute',
                  left: n,
                  top: 1,
                  width: 2,
                  height: 34,
                  backgroundColor: color,
                  borderRadius: 1,
                }}
              />
              <View
                style={{
                  position: 'absolute',
                  top: n,
                  left: 1,
                  height: 2,
                  width: 34,
                  backgroundColor: color,
                  borderRadius: 1,
                }}
              />
            </React.Fragment>
          ))}
          {[2, 26].map(n => (
            <View
              key={n}
              style={[
                styles.piece,
                line,
                { width: 9, height: 9, top: n, left: n, borderRadius: 6 },
              ]}
            />
          ))}
          {['45deg', '-45deg'].map(angle => (
            <View
              key={angle}
              style={{
                position: 'absolute',
                top: 1,
                left: 29,
                width: 2.5,
                height: 11,
                backgroundColor: color,
                borderRadius: 2,
                transform: [{ rotate: angle }],
              }}
            />
          ))}
        </>
      )}
      {id === 2 && tiles(['1', '', '3', '', '5', '', '7', '', '9'], 12, 3)}
      {id === 3 && (
        <>
          <View
            style={[
              styles.piece,
              line,
              {
                top: 4,
                left: 2,
                width: 21,
                height: 27,
                transform: [{ rotate: '-15deg' }],
              },
            ]}
          />
          <View
            style={[
              styles.tile,
              {
                top: 5,
                left: 13,
                width: 21,
                height: 27,
                borderRadius: 5,
                backgroundColor: color,
                transform: [{ rotate: '12deg' }],
              },
            ]}
          >
            <View
              style={{
                width: 10,
                height: 10,
                borderRadius: 2,
                backgroundColor: 'white',
                transform: [{ rotate: '45deg' }],
              }}
            />
          </View>
        </>
      )}
      {id === 4 &&
        (illustration
          ? tiles(['1', '2', '3', '4', null, '5', '7', '8', '6'], 12, 3)
          : tiles(['1', '2', '3', null], 18, 2))}
    </View>
  );
}

export function Arrow({ back = false }) {
  return (
    <View
      style={{
        width: 10,
        height: 10,
        borderTopWidth: 2,
        borderRightWidth: 2,
        borderColor: '#343554',
        marginLeft: back ? 4 : -4,
        transform: [{ rotate: back ? '-135deg' : '45deg' }],
      }}
    />
  );
}
export function Sliders() {
  return (
    <View style={{ gap: 7 }}>
      {[3, 11].map(left => (
        <View
          key={left}
          style={{
            height: 2,
            width: 20,
            borderRadius: 1,
            backgroundColor: '#353653',
          }}
        >
          <View
            style={{
              position: 'absolute',
              top: -2.5,
              left,
              width: 7,
              height: 7,
              borderRadius: 4,
              borderWidth: 1.8,
              borderColor: '#353653',
              backgroundColor: '#faf9ff',
            }}
          />
        </View>
      ))}
    </View>
  );
}

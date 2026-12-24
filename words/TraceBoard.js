import React, { useRef, useEffect, useState } from 'react';
import { Animated, View, AccessibilityInfo } from 'react-native';
import { slide } from './trace';

export function TraceBoard({
  cells,
  found,
  path,
  preview,
  commit,
  lock,
  children,
}) {
  const width = useRef(0),
    stroke = useRef(null);
  const [reader, read] = useState(false);
  const [tracking, track] = useState(false);
  const point = useRef(new Animated.ValueXY()).current;
  useEffect(() => {
    let alive = true;
    const sub = AccessibilityInfo.addEventListener('screenReaderChanged', read);
    AccessibilityInfo.isScreenReaderEnabled().then(v => {
      if (alive) read(v);
    });
    return () => {
      alive = false;
      sub.remove();
      lock?.(false);
    };
  }, [lock]);
  const position = e => ({
    x: e.nativeEvent.locationX,
    y: e.nativeEvent.locationY,
  });
  function move(e) {
    const s = stroke.current;
    if (!s) return;
    const p = position(e);
    if (!Number.isFinite(p.x + p.y)) return;
    if (Math.hypot(p.x - s.first.x, p.y - s.first.y) > 8) s.dragged = true;
    const result = slide(cells, s.path, s.blocked, s.prev, p, width.current);
    if (result !== s.path) {
      s.path = result;
      preview(result);
    }
    s.prev = p;
    point.setValue(p);
  }
  function finish(cancel) {
    const s = stroke.current;
    if (!s) return;
    stroke.current = null;
    lock?.(false);
    track(false);
    if (cancel) preview(s.before);
    else if (s.dragged) commit(s.path);
    else {
      preview(s.before);
      commit(s.path, s.tile, s.before);
    }
  }
  return (
    <View
      testID="trace-board"
      onLayout={e => {
        width.current = e.nativeEvent.layout.width;
      }}
      onStartShouldSetResponder={() => !reader && width.current > 0}
      onResponderGrant={e => {
        const first = position(e),
          blocked = new Set(found.flat());
        const [tile] = slide(cells, [], blocked, first, first, width.current);
        if (tile === undefined) return;
        lock?.(true);
        stroke.current = {
          first,
          prev: first,
          tile,
          blocked,
          path:
            tile === path[path.length - 1] ||
            (!path.includes(tile) &&
              (!path.length ||
                slide(cells, path, blocked, first, first, width.current) !==
                  path))
              ? path
              : [],
          before: path,
          dragged: false,
        };
        track(true);
        move(e);
        return true;
      }}
      onResponderMove={move}
      onResponderRelease={e => {
        move(e);
        finish(false);
      }}
      onResponderTerminationRequest={() => false}
      onResponderTerminate={() => finish(true)}
    >
      <View pointerEvents={reader ? 'auto' : 'none'} style={{ gap: 5 }}>
        {children}
      </View>
      {tracking && (
        <Animated.View
          pointerEvents="none"
          style={{
            position: 'absolute',
            top: -20,
            left: -20,
            width: 40,
            height: 40,
            borderRadius: 20,
            borderWidth: 2,
            borderColor: '#6146c1',
            backgroundColor: '#8661ff35',
            transform: point.getTranslateTransform(),
          }}
        />
      )}
    </View>
  );
}

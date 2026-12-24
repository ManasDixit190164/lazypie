import { adjacent } from './rules';

// Sample intermediate points so even a single coalesced motion event crosses every tile.
export function slide(cells, initial, blocked, from, to, width) {
  const pitch = (width + 5) / 4;
  const steps = Math.max(
    1,
    Math.ceil(Math.hypot(to.x - from.x, to.y - from.y) / (pitch * 0.2)),
  );
  let path = initial;
  for (let k = 1; k <= steps; k++) {
    const x = (from.x + ((to.x - from.x) * k) / steps + 2.5) / pitch;
    const y = (from.y + ((to.y - from.y) * k) / steps + 2.5) / pitch;
    if (x < 0 || y < 0 || x >= 4 || y >= 4) continue;
    const i = Math.floor(y) * 4 + Math.floor(x);
    if (
      Math.abs((x % 1) - 0.5) > 0.39 ||
      Math.abs((y % 1) - 0.5) > 0.39 ||
      !cells[i] ||
      blocked.has(i)
    )
      continue;
    const last = path[path.length - 1];
    if (i === last) continue;
    if (path.length >= 2 && path[path.length - 2] === i)
      path = path.slice(0, -1);
    else if (
      !path.length ||
      (adjacent(last, i) && !path.includes(i) && path.length < 6)
    )
      path = [...path, i];
  }
  return path;
}

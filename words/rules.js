import { shuffle } from '../logic';

export const groups = [
  [
    'Explore',
    '#c4eee7',
    [
      ['hunt', 'Word Search', 'Find three straight lines'],
      ['ladder', 'Word Ladder', 'Change one letter per step'],
      ['sets', 'Word Families', 'Sort words by theme'],
      ['pairs', 'Twin Tiles', 'Match hidden word pairs'],
      ['chain', 'Last to First', 'Link words by their ends'],
    ],
  ],
  [
    'Build',
    '#ffe0c9',
    [
      ['vowels', 'Vowel Drop', 'Replace the missing vowels'],
      ['prune', 'Trim Three', 'Remove three extra letters'],
      ['weave', 'Letter Loom', 'Interleave two strands'],
      ['hidden', 'Inside Story', 'Spot a word across a gap'],
      ['guess', 'Six Chances', 'Reveal a word letter by letter'],
    ],
  ],
  [
    'Decode',
    '#e1d7ff',
    [
      ['number', 'Number Key', 'Convert numbers into letters'],
      ['shift', 'Letter Shift', 'Roll the alphabet back'],
      ['morse', 'Dot Dash', 'Read a Morse transmission'],
      ['mirror', 'Mirror Code', 'Pair opposite letters'],
      ['phone', 'Pocket Dial', 'Read a phone keypad'],
    ],
  ],
  [
    'Think',
    '#ffd7e5',
    [
      ['opposite', 'Polar Pairs', 'Find the opposite'],
      ['similar', 'Same Sense', 'Find a similar meaning'],
      ['rhyme', 'Sound Match', 'Find a rhyme'],
      ['join', 'Two Halves', 'Complete a compound word'],
      ['odd', 'Outlier', 'Spot the odd word'],
      ['spell', 'Spell Check', 'Choose the correct spelling'],
    ],
  ],
];
export const catalog = [
  ['trail', 'Letter Trails', 'Trace three words around a block', '#bdece7'],
  ...groups.flatMap(([, color, list]) => list.map(g => [...g, color])),
];
export const alphabet = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ';
export const lexicon = `MOON NIGHT PLANET|Space
WAVE BEACH ISLAND|Seaside
LEAF PLANT FOREST|Woodland
RAIN CLOUD BREEZE|Weather
BOOK PAPER PENCIL|School
CAKE HONEY COOKIE|Sweet treats
MILK BREAD BUTTER|Breakfast
LION TIGER MONKEY|Wild animals
BIRD EAGLE PARROT|Wings
ROSE TULIP ORCHID|Flowers
BALL COACH PLAYER|Sports
ROAD TRAIN BRIDGE|Travel
STAR COMET ROCKET|Sky
SHIP OCEAN ANCHOR|Sailing
FORK PLATE NAPKIN|Table
BEAR MOUSE RABBIT|Animals
PEAR MANGO BANANA|Fruits
DRUM FLUTE GUITAR|Music
SAND STONE PEBBLE|Ground
TREE GRASS GARDEN|Outdoors
FISH SHARK TURTLE|Sea life
RING CHAIN SILVER|Jewellery
HAND HEART FINGER|Body
BLUE GREEN PURPLE|Colours`
  .split('\n')
  .map(s => {
    const [words, theme] = s.split('|');
    return { words: words.split(' '), theme };
  });
const categories = [
  'FRUIT APPLE PEAR MANGO LIME',
  'BIRDS CROW DUCK SWAN OWL',
  'COLOURS RED BLUE PINK GREEN',
  'SPORTS GOLF RUGBY TENNIS CRICKET',
  'TOOLS HAMMER SAW DRILL PLIERS',
  'SHAPES CIRCLE OVAL SQUARE STAR',
  'MUSIC HARP FLUTE DRUM PIANO',
  'CLOTHES SHIRT SKIRT SOCK COAT',
  'PLANETS MARS EARTH VENUS SATURN',
  'FLOWERS ROSE TULIP DAISY LOTUS',
  'VEHICLES CAR TRAIN BUS VAN',
  'SPICES CUMIN PEPPER CLOVE CHILLI',
].map(s => s.split(' '));
const banks = {
  opposite:
    'HOT:COLD BIG:SMALL UP:DOWN DARK:LIGHT OPEN:CLOSED EMPTY:FULL EASY:HARD WET:DRY FAST:SLOW START:FINISH NORTH:SOUTH EARLY:LATE LAUGH:CRY OVER:UNDER DEEP:SHALLOW TRUE:FALSE LOUD:QUIET',
  similar:
    'FAST:QUICK HAPPY:GLAD TINY:SMALL LARGE:BIG BEGIN:START END:FINISH SILENT:QUIET GIFT:PRESENT SMART:CLEVER ANGRY:MAD NEAR:CLOSE BRAVE:BOLD SIMPLE:EASY STONE:ROCK NEAT:TIDY JUMP:LEAP',
  rhyme:
    'BLUE:SHOE STAR:CAR HAIR:BEAR LIGHT:KITE CAKE:LAKE RAIN:TRAIN TREE:BEE HOUSE:MOUSE MOON:SPOON CAT:HAT SNOW:GLOW BOAT:GOAT KING:RING BOOK:LOOK DAY:PLAY FOX:BOX',
  join: 'RAIN:BOW SUN:FLOWER TOOTH:BRUSH BUTTER:FLY FOOT:BALL PAN:CAKE NOTE:BOOK SNOW:MAN SEA:SHELL CUP:BOARD AIR:PORT DOOR:BELL KEY:HOLE POP:CORN STAR:FISH EAR:RING',
  spell:
    'APPLE:APLE:APPLL BANANA:BANNANA:BANANNA FRIEND:FREIND:FRIND SCHOOL:SCOOL:SHCOOL TOMORROW:TOMMOROW:TOMOROW BEAUTIFUL:BEUTIFUL:BEAUTIFULL BECAUSE:BECAUSSE:BECUASE LITTLE:LITLE:LITTEL PEOPLE:PEOPL:PEPOLE PURPLE:PURPEL:PURPPLE PENCIL:PENSIL:PENCILL ELEPHANT:ELEFANT:ELEPHENT BRIDGE:BRIGE:BRIDJE LIBRARY:LIBARY:LIBRERY',
  hidden:
    'CAT:MUSIC_AT_HOME DOG:DO_GO_OUT OWL:HOW_LATE BEE:BE_EARLY ANT:CAN_TOM_GO HEN:THE_NEST CAR:MUSIC_ART STAR:LAST_ART EAR:THE_ART FOX:OF_OXEN TEA:WHITE_APPLE RED:PURE_DREAM SUN:THIS_UNCLE RUN:OUR_UNION',
  ladder:
    'COLD:CORD:CARD:WARD:WARM CAT:COT:DOT:DOG HEAD:HEAL:TEAL:TELL:TALL:TAIL HIT:HOT:DOT:DOG:COG PIG:BIG:BAG:BAT:CAT BOOK:COOK:COOL:POOL HAND:BAND:BEND:SEND:SAND LOVE:LIVE:GIVE:GAVE:GAME FISH:DISH:DASH:CASH:CAST MILK:SILK:SILL:HILL:BILL DARK:PARK:PART:PORT:FORT MICE:MILE:MALE:SALE:SAFE',
  chain:
    'RAIN:NEST:TIGER:RING:GOAT MOON:NET:TREE:EAR:ROSE STAR:ROAD:DRUM:MILK:KITE APPLE:EGG:GOAT:TOWN:NOSE LION:NUT:TRAIN:NIGHT:TENT FISH:HAT:TOY:YAK:KING DUCK:KEY:YARN:NAIL:LAMP COAT:TREE:ELF:FAN:NUT BEAR:ROPE:EAR:RAT:TIN BELL:LIME:EGG:GUM:MAT',
};
const morse =
  '.- -... -.-. -.. . ..-. --. .... .. .--- -.- .-.. -- .- -. --- .--. --.- .-. ... - ..- ...- .-- -..- -.-- --..'.split(
    ' ',
  );
export function encode(id, word, shift = 1) {
  return [...word]
    .map(c => {
      const n = alphabet.indexOf(c);
      switch (id) {
        case 'number':
          return String(n + 1);
        case 'shift':
          return alphabet[(n + shift) % 26];
        case 'mirror':
          return alphabet[25 - n];
        case 'morse':
          return morse[n];
        case 'phone':
          return '22233344455566677778889999'[n];
        default:
          return c;
      }
    })
    .join(' ');
}
export function adjacent(a, b, n = 4) {
  return (
    Math.abs((a % n) - (b % n)) +
      Math.abs(Math.floor(a / n) - Math.floor(b / n)) ===
    1
  );
}
export function transform(i, n, turn) {
  let x = i % n,
    y = Math.floor(i / n);
  if (turn >= 4) x = n - 1 - x;
  for (let j = 0; j < turn % 4; j++) [x, y] = [n - 1 - y, x];
  return y * n + x;
}
export function board(hunt, entry, turn) {
  const n = hunt ? 6 : 4;
  const cells = Array.from({ length: n * n }, () =>
    hunt ? alphabet[Math.floor(Math.random() * 26)] : '',
  );
  const words = entry.words;
  const routes = hunt
    ? [
        [0, 1, 2, 3, 4, 5],
        [6, 13, 20, 27, 34],
        [11, 17, 23, 29],
      ]
    : Math.random() < 0.5
    ? [
        [0, 4, 8, 12],
        [1, 2, 3, 7, 6],
        [9, 13, 14, 10, 11, 15],
      ]
    : [
        [0, 1, 2, 3],
        [4, 8, 9, 10, 6],
        [7, 11, 15, 14, 13, 12],
      ];
  const paths = routes.map(route => {
    const p = route.map(k => transform(k, n, turn));
    if (Math.random() < 0.5) p.reverse();
    const word = words.find(w => w.length === p.length);
    p.forEach((v, j) => {
      cells[v] = word[j];
    });
    return p;
  });
  return {
    n,
    cells,
    paths,
    words: paths.map(p => p.map(i => cells[i]).join('')),
    theme: entry.theme,
  };
}
export const take = (a, i) => a[i % a.length];
function rows(id) {
  return banks[id]
    .toUpperCase()
    .split(' ')
    .map(s => s.split(':'));
}
export function makeRound(id, index) {
  const entry = take(lexicon, index);
  if (id === 'trail' || id === 'hunt')
    return board(id === 'hunt', entry, index % 8);
  const cats = shuffle(categories);
  if (id === 'sets')
    return {
      groups: cats.slice(0, 3),
      items: shuffle(cats.slice(0, 3).flatMap(c => c.slice(1))),
    };
  if (id === 'pairs') {
    const words = shuffle(
      entry.words.concat(take(lexicon, index + 1).words),
    ).slice(0, 6);
    return { items: shuffle([...words, ...words]) };
  }
  if (id === 'odd') {
    const answer = cats[1][1];
    return {
      answer,
      prompt: 'Which one belongs elsewhere?',
      items: shuffle([...shuffle(cats[0].slice(1)).slice(0, 3), answer]),
      hint: cats[0][0],
    };
  }
  if (banks[id]) {
    const all = rows(id),
      [first, second, ...rest] = take(all, index);
    if (id === 'hidden')
      return {
        answer: first,
        phrase: second.replace(/_/g, ' '),
        clue: take(
          [
            'A pet that purrs',
            'A pet that barks',
            'A night bird',
            'A honey maker',
            'A tiny insect',
            'A bird that lays eggs',
            'A vehicle',
            'It shines at night',
            'You hear with it',
            'A wild animal',
            'A hot drink',
            'A colour',
            'It lights our day',
            'Move quickly on foot',
          ],
          index,
        ),
      };
    if (id === 'spell')
      return {
        answer: first,
        prompt: 'Which spelling is correct?',
        items: shuffle([first, second, ...rest]),
      };
    if (id === 'chain' || id === 'ladder') {
      const route = [first, second, ...rest];
      return { route, items: shuffle(route.slice(1, -1)) };
    }
    const wrong = shuffle(
      all.filter(([w, a]) => w !== first && a !== second && a !== first),
    )
      .slice(0, 3)
      .map(x => x[1]);
    return {
      answer: second,
      prompt: first,
      clue:
        id === 'join'
          ? take(
              [
                'A colourful arc',
                'A tall yellow bloom',
                'For cleaning teeth',
                'An insect with wings',
                'A game with a ball',
                'A flat breakfast treat',
                'For writing notes',
                'A figure built in winter',
                'A beach find',
                'Storage for dishes',
                'Where planes land',
                'It rings for visitors',
                'Where a key goes',
                'A cinema snack',
                'An ocean animal',
                'Jewellery',
              ],
              index,
            )
          : null,
      items: shuffle([second, ...wrong]),
    };
  }
  const answer = entry.words[Math.floor(index / lexicon.length) % 3],
    shift = (index % 4) + 1;
  const letters = [...answer];
  const noise = shuffle([...alphabet].filter(c => !letters.includes(c))).slice(
    0,
    3,
  );
  const items = letters.slice();
  noise.forEach(c =>
    items.splice(Math.floor(Math.random() * (items.length + 1)), 0, c),
  );
  return {
    answer,
    theme: entry.theme,
    shift,
    items,
    code: encode(id, answer, shift),
    rack: shuffle(items),
    strands: [0, 1].map(i => letters.filter((_, j) => j % 2 === i)),
  };
}

// Element types of menu files: their settings (in the order they are written) and what a new one
// looks like. Field kinds: int, text, color, bool, select, lines (list of strings), shape,
// options (value: text), items (entries of lists/grids), from (items-from), values (use entries).

const COMMON_TAIL = ['show-if'];

export const FIELDS = {
  label: [['x', 'int'], ['y', 'int'], ['text', 'text'], ['color', 'color'], ['width', 'int'],
    ['align', 'select', ['left', 'center', 'right']], ['shadow', 'bool'], ['wrap', 'bool'], ['line-height', 'int'],
    ['bold', 'bool'], ['italic', 'bool'], ['underline', 'bool'], ['strikethrough', 'bool'], ['font', 'font']],
  button: [['x', 'int'], ['y', 'int'], ['width', 'int'], ['height', 'int'], ['text', 'text'], ['tint', 'color'],
    ['color', 'color'], ['icon', 'text'], ['head-size', 'select', ['8', '16', '24', '32']], ['tooltip', 'text'],
    ['actions', 'lines'], ['permission', 'text'], ['enabled-if', 'lines'], ['disabled-tooltip', 'text'], ['frame', 'text'],
    ['font', 'font']],
  panel: [['x', 'int'], ['y', 'int'], ['width', 'int'], ['height', 'int'], ['shape', 'shape'], ['frame', 'text'],
    ['tint', 'color'], ['tooltip', 'text'], ['actions', 'lines']],
  hitbox: [['x', 'int'], ['y', 'int'], ['width', 'int'], ['height', 'int'], ['tooltip', 'text'], ['actions', 'lines'],
    ['permission', 'text']],
  icon: [['x', 'int'], ['y', 'int'], ['item', 'text'], ['count', 'text'], ['item-tooltip', 'bool'], ['tint', 'color'],
    ['tooltip', 'text'], ['actions', 'lines']],
  list: [['id', 'text'], ['x', 'int'], ['y', 'int'], ['width', 'int'], ['rows', 'int'], ['row-height', 'int'],
    ['item-tooltip', 'bool'], ['head-size', 'select', ['8', '16', '24', '32']], ['items', 'items'], ['items-from', 'from'],
    ['item', 'item'], ['font', 'font']],
  grid: [['id', 'text'], ['x', 'int'], ['y', 'int'], ['cols', 'int'], ['rows', 'int'], ['cell', 'int'], ['size', 'int'],
    ['frame', 'text'], ['item-tooltip', 'bool'], ['head-size', 'select', ['8', '16', '24', '32']], ['items', 'items'],
    ['items-from', 'from'], ['item', 'item'], ['font', 'font']],
  slider: [['x', 'int'], ['y', 'int'], ['width', 'int'], ['var', 'text'], ['min', 'int'], ['max', 'int'], ['step', 'text'],
    ['tint', 'color'], ['tooltip', 'text'], ['actions', 'lines']],
  checkbox: [['x', 'int'], ['y', 'int'], ['var', 'text'], ['text', 'text'], ['color', 'color'], ['tooltip', 'text'],
    ['actions', 'lines'], ['font', 'font']],
  choice: [['x', 'int'], ['y', 'int'], ['width', 'int'], ['height', 'int'], ['var', 'text'], ['options', 'options'],
    ['tint', 'color'], ['tooltip', 'text'], ['actions', 'lines'], ['font', 'font']],
  bar: [['x', 'int'], ['y', 'int'], ['width', 'int'], ['height', 'select', ['8', '16']], ['value', 'text'], ['max', 'text'],
    ['fill', 'fill'], ['text', 'text'], ['tooltip', 'text'], ['frame', 'text'], ['font', 'font']],
  image: [['x', 'int'], ['y', 'int'], ['image', 'text'], ['width', 'int'], ['height', 'int'], ['scale', 'text'], ['tint', 'color'], ['tooltip', 'text'], ['actions', 'lines']],
  head: [['x', 'int'], ['y', 'int'], ['player', 'text'], ['size', 'select', ['8', '16', '24', '32']], ['tooltip', 'text'],
    ['actions', 'lines']],
  tabs: [['id', 'text'], ['x', 'int'], ['y', 'int'], ['width', 'int'], ['height', 'int'], ['var', 'text'], ['frame', 'text'],
    ['inactive-tint', 'color'], ['tabs', 'yaml'], ['font', 'font']],
  scroll: [['id', 'text'], ['x', 'int'], ['y', 'int'], ['width', 'int'], ['height', 'int'], ['step', 'int'], ['frame', 'text'],
    ['elements', 'yaml']],
  section: [['id', 'text'], ['x', 'int'], ['y', 'int'], ['width', 'int'], ['height', 'int'], ['title', 'text'], ['group', 'text'],
    ['open', 'bool'], ['var', 'text'], ['frame', 'text'], ['tint', 'color'], ['elements', 'yaml'], ['font', 'font']],
  segments: [['x', 'int'], ['y', 'int'], ['width', 'int'], ['height', 'int'], ['var', 'text'], ['options', 'options'],
    ['tint', 'color'], ['selected-tint', 'color'], ['tooltip', 'text'], ['actions', 'lines'], ['font', 'font']],
  stepper: [['x', 'int'], ['y', 'int'], ['width', 'int'], ['var', 'text'], ['min', 'int'], ['max', 'int'], ['step', 'text'],
    ['text', 'text'], ['tint', 'color'], ['tooltip', 'text'], ['actions', 'lines'], ['font', 'font']],
  table: [['id', 'text'], ['x', 'int'], ['y', 'int'], ['width', 'int'], ['rows', 'int'], ['row-height', 'int'], ['header', 'bool'],
    ['header-color', 'color'], ['frame', 'text'], ['columns', 'yaml'], ['items', 'items'], ['items-from', 'from'], ['item', 'item'],
    ['font', 'font']],
  badge: [['x', 'int'], ['y', 'int'], ['text', 'text'], ['color', 'color'], ['text-color', 'color'], ['hide-zero', 'bool'],
    ['tooltip', 'text']],
  chart: [['x', 'int'], ['y', 'int'], ['width', 'int'], ['height', 'int'], ['values', 'text'], ['labels', 'text'], ['max', 'text'],
    ['fill', 'fill'], ['frame', 'text'], ['gap', 'int'], ['tooltip', 'text']],
  use: [['use', 'use'], ['x', 'int'], ['y', 'int'], ['values', 'values']],
};

// clickable elements can have a cooldown (wait time per player, kept in the player's data)
for (const k of ['button', 'panel', 'hitbox', 'icon', 'image', 'head']) {
  // a cooldown is stored under the element's id (or a shared cooldown-key)
  if (!FIELDS[k].some((f) => f[0] === 'id')) FIELDS[k].unshift(['id', 'text']);
  FIELDS[k].push(['cooldown', 'text'], ['cooldown-key', 'text']);
  if (k === 'button') FIELDS[k].push(['cooldown-tooltip', 'text']);
  FIELDS[k].push(['cooldown-message', 'text']);
}
for (const k of Object.keys(FIELDS)) FIELDS[k].push(['show-if', 'lines']);

/** Settings of one entry of a list (grids also have tint). */
export const ITEM_FIELDS = {
  list: [['text', 'text'], ['icon', 'text'], ['count', 'text'], ['color', 'color'], ['tooltip', 'text'],
    ['actions', 'lines'], ['permission', 'text'], ['show-if', 'lines'], ['selected-if', 'lines']],
  grid: [['text', 'text'], ['icon', 'text'], ['count', 'text'], ['color', 'color'], ['tint', 'color'], ['tooltip', 'text'],
    ['actions', 'lines'], ['permission', 'text'], ['show-if', 'lines'], ['selected-if', 'lines']],
  table: [['cells', 'lines'], ['color', 'color'], ['tooltip', 'text'], ['actions', 'lines'], ['permission', 'text'],
    ['show-if', 'lines'], ['selected-if', 'lines']],
};

export const TYPES = ['label', 'button', 'panel', 'hitbox', 'icon', 'list', 'grid', 'slider', 'checkbox', 'choice', 'bar', 'image', 'head', 'tabs', 'scroll',
  'section', 'segments', 'stepper', 'table', 'badge', 'chart'];

/** Element types that came after 1.0, and the version. */
export const TYPE_SINCE = { section: '1.6', segments: '1.6', stepper: '1.6', table: '1.6', badge: '1.6', chart: '1.6' };

/** Field names that map to i18n keys (f_...). */
export const FIELD_KEY = {
  x: 'f_x', y: 'f_y', text: 'f_text', color: 'f_color', width: 'f_width', height: 'f_height', scale: 'f_scale', align: 'f_align',
  shadow: 'f_shadow', tint: 'f_tint', 'text-color': 'f_textColor', 'inactive-tint': 'f_inactiveTint', fill: 'f_fill', tooltip: 'f_tooltip', actions: 'f_actions',
  permission: 'f_permission', frame: 'f_frame', icon: 'f_icon', 'enabled-if': 'f_enabledIf',
  'disabled-tooltip': 'f_disabledTooltip', 'show-if': 'f_showIf', shape: 'f_shape', item: 'f_item', count: 'f_count',
  id: 'f_id', rows: 'f_rows', 'row-height': 'f_rowHeight', cols: 'f_cols', cell: 'f_cell', size: 'f_size', var: 'f_var',
  min: 'f_min', max: 'f_max', step: 'f_step', options: 'f_options', use: 'f_use', values: 'f_values',
  'items-from': 'itemsFrom', wrap: 'f_wrap', 'line-height': 'f_lineHeight', 'item-tooltip': 'f_itemTooltip',
  value: 'f_value', image: 'f_image', player: 'f_player', 'head-size': 'f_headSize', cooldown: 'f_cooldown',
  'cooldown-key': 'f_cooldownKey', 'selected-if': 'f_selectedIf', bold: 'f_bold', italic: 'f_italic', underline: 'f_underline', strikethrough: 'f_strike', tabs: 'f_tabs', elements: 'f_elements', 'cooldown-tooltip': 'f_cooldownTooltip', 'cooldown-message': 'f_cooldownMessage', font: 'f_font',
  title: 'f_title', group: 'f_group', open: 'f_open', 'selected-tint': 'f_selectedTint', header: 'f_header',
  'header-color': 'f_headerColor', columns: 'f_columns', cells: 'f_cells', 'hide-zero': 'f_hideZero', labels: 'f_labels', gap: 'f_gap',
  'chart.values': 'f_chartValues', 'chart.max': 'f_chartMax', 'stepper.text': 'f_stepperText', 'section.elements': 'f_sectionElements',
  'section.var': 'f_sectionVar',
};

/** A new element of this type at (x, y). */
export function create(type, x, y, de) {
  const tx = (d, e) => (de ? d : e);
  switch (type) {
    case 'label': return { type, x, y, text: tx('Text', 'Text') };
    case 'button': return { type, x, y, width: 64, text: 'Button', actions: [tx('message: Klick!', 'message: Click!')] };
    case 'panel': return { type, x, y, width: 48, height: 32, frame: 'slot' };
    case 'hitbox': return { type, x, y, width: 16, height: 16, tooltip: tx('Klickfläche', 'Click area') };
    case 'icon': return { type, x, y, item: 'diamond' };
    case 'list': return { type, x, y, width: 120, rows: 3, items: [{ text: tx('Eintrag 1', 'Entry 1') }, { text: tx('Eintrag 2', 'Entry 2') }] };
    case 'grid': return { type, x, y, cols: 4, rows: 1, items: [{ icon: 'diamond', count: 64 }, { icon: 'emerald' }] };
    case 'slider': return { type, x, y, width: 96, var: 'wert', min: 0, max: 10 };
    case 'checkbox': return { type, x, y, var: 'option', text: tx('Option', 'Option') };
    case 'choice': return { type, x, y, width: 80, var: 'modus', options: tx(['leicht', 'normal', 'schwer'], ['easy', 'normal', 'hard']) };
    case 'bar': return { type, x, y, width: 100, value: 30, max: 100, text: '30 / 100' };
    case 'image': return { type, x, y, image: 'logo' };
    case 'head': return { type, x, y, player: '%player%', size: 32 };
    case 'scroll': return {
      type, x, y, width: 120, height: 64, frame: 'slot', elements: Array.from({ length: 8 }, (_, i) => (
        { type: 'label', x: 4, y: 4 + i * 18, text: tx('Zeile ', 'Row ') + (i + 1) })),
    };
    case 'tabs': return {
      type, x, y, width: 160, height: 96, tabs: [
        { id: 'one', title: tx('Erster', 'First'), elements: [{ type: 'label', x: 6, y: 6, text: tx('Inhalt 1', 'Content 1') }] },
        { id: 'two', title: tx('Zweiter', 'Second'), elements: [{ type: 'label', x: 6, y: 6, text: tx('Inhalt 2', 'Content 2') }] },
      ],
    };
    case 'section': return {
      type, x, y, width: 160, height: 56, title: tx('Mehr anzeigen', 'Show more'),
      elements: [{ type: 'label', x: 6, y: 6, text: tx('Inhalt', 'Content') }],
    };
    case 'segments': return { type, x, y, width: 120, var: 'modus', options: tx(['leicht', 'normal', 'schwer'], ['easy', 'normal', 'hard']) };
    case 'stepper': return { type, x, y, width: 64, var: 'anzahl', min: 1, max: 64 };
    case 'table': return {
      type, x, y, width: 160, rows: 3,
      columns: [{ title: tx('Spieler', 'Player') }, { title: tx('Punkte', 'Points'), width: 48, align: 'right' }],
      items: [{ cells: ['Steve', '120'] }, { cells: ['Alex', '95'] }],
    };
    case 'badge': return { type, x, y, text: '3' };
    case 'chart': return { type, x, y, width: 120, height: 48, values: '3, 5, 2, 8, 6', labels: tx('Mo, Di, Mi, Do, Fr', 'Mo, Tu, We, Th, Fr') };
    default: return { type, x, y };
  }
}

/** Default value a control's variable gets when it is created. */
export function defaultFor(el) {
  if (el.type === 'slider') return String(el.min ?? 0);
  if (el.type === 'checkbox') return 'false';
  if (el.type === 'stepper') return String(el.min ?? 0);
  if (el.type === 'section') return el.group ? '' : 'false';
  if (el.type === 'choice' || el.type === 'segments') {
    const o = el.options;
    return Array.isArray(o) ? String(o[0] ?? '') : o && typeof o === 'object' ? Object.keys(o)[0] ?? '' : '';
  }
  return '';
}

/** Kind of an element for the schema ("use" entries, unknown types). */
export const kindOf = (el) => (el && el.use != null ? 'use' : String(el?.type ?? '').toLowerCase());

/**
 * Sets key to value and keeps the keys in schema order (type first, unknown keys at the end).
 * Empty values (undefined, '', empty list) remove the key.
 */
export function setField(el, key, value) {
  const empty = value === undefined || value === null || value === '' || (Array.isArray(value) && value.length === 0);
  const order = ['type', ...(FIELDS[kindOf(el)] || []).map((f) => f[0])];
  const next = { ...el };
  if (empty) delete next[key];
  else next[key] = value;
  const out = {};
  for (const k of order) if (k in next) out[k] = next[k];
  for (const k of Object.keys(next)) if (!(k in out)) out[k] = next[k];
  return out;
}

// ------------------------------------------------------------------ Glyphwork versions

/**
 * Glyphwork versions the designer can write menus for (oldest first). Versions after RELEASED are
 * in the works: what is already on main goes live here on every push, so it is shown as
 * "not released yet" and is never the default. On a release, set RELEASED to it (and add the next
 * version once something new for it is committed).
 */
export const VERSIONS = ['1.0', '1.1', '1.2', '1.3', '1.4', '1.5', '1.6'];
export const RELEASED = '1.5';
export const LATEST = RELEASED;

/** Whether a version is not released yet. */
export const unreleased = (v) => compareVersions(v, RELEASED) > 0;

/**
 * Changed behavior (not settings) and the version it came with, for the preview: with an older
 * version chosen it draws like that version did.
 */
export const BEHAVIOR = {
  keepPlace: '1.2',   // elements 24 px or higher keep their place with a player head
  edgeCut: '1.5',     // labels without a width end at the right edge of the menu
};

/** Whether the chosen version has this behavior (no version given: the newest). */
export function behaves(target, what) {
  return target == null || compareVersions(target, BEHAVIOR[what]) >= 0;
}

/** Settings that came after 1.0: "type.key" -> version. Everything else works since 1.0. */
export const SINCE = {
  'image.width': '1.1',
  'image.height': '1.1',
  'image.scale': '1.1',
  'button.head-size': '1.2',
  'label.font': '1.4',
  'button.font': '1.4',
  'list.font': '1.4',
  'grid.font': '1.4',
  'checkbox.font': '1.4',
  'choice.font': '1.4',
  'tabs.font': '1.4',
  'bar.font': '1.5',
};

/** Values that came after 1.0: icons from the GUI atlas ("gui:hud/heart/full"). */
const VALUE_SINCE = [
  { keys: ['icon', 'item'], test: (v) => /^\s*gui:/i.test(v), since: '1.1', what: 'gui:' },
];

/** -1, 0 or 1 like a comparator ("1.10" is newer than "1.9"). */
export function compareVersions(a, b) {
  const pa = String(a).split('.').map(Number);
  const pb = String(b).split('.').map(Number);
  for (let i = 0; i < Math.max(pa.length, pb.length); i++) {
    const d = (pa[i] || 0) - (pb[i] || 0);
    if (d) return Math.sign(d);
  }
  return 0;
}

/** The version a setting of this element type needs, or null if it works since 1.0. */
export function sinceOf(type, key) {
  return SINCE[`${type}.${key}`] || null;
}

/**
 * Everything in the menu that needs a newer Glyphwork than target: [{ top, key, since }], top =
 * index of the element at the top level (nested elements of scroll panes and tabs count to theirs).
 */
export function newerThan(menu, target) {
  const out = [];
  const seen = new Set();
  const note = (top, key, since) => {
    const k = `${top}|${key}|${since}`;
    if (compareVersions(since, target) > 0 && !seen.has(k)) {
      seen.add(k);
      out.push({ top, key, since });
    }
  };
  const visit = (node, top, type) => {
    if (Array.isArray(node)) { node.forEach((n) => visit(n, top, type)); return; }
    if (!node || typeof node !== 'object') return;
    const t = typeof node.type === 'string' ? node.type.toLowerCase() : type;
    if (typeof node.type === 'string' && TYPE_SINCE[t]) note(top, `type: ${t}`, TYPE_SINCE[t]);
    for (const [k, v] of Object.entries(node)) {
      const s = node.type ? sinceOf(t, k) : null;
      if (s) note(top, k, s);
      if (t === 'bar' && k === 'fill' && v && typeof v === 'object' && !Array.isArray(v)) note(top, 'fill: {…}', '1.5');
      if (typeof v === 'string') {
        for (const r of VALUE_SINCE) if (r.keys.includes(k) && r.test(v)) note(top, `${k}: ${r.what}`, r.since);
      } else {
        visit(v, top, k === 'elements' || k === 'tabs' ? null : t);
      }
    }
  };
  (menu?.elements || []).forEach((el, i) => visit(el, i, null));
  // templates and forms are shared by all elements
  for (const key of ['templates', 'forms']) if (menu?.[key]) visit(menu[key], -1, null);
  return out;
}

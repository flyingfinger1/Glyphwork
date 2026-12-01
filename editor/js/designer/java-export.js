// Turns a YAML menu (as parsed into plain objects) into Java code that builds the same screen with
// Glyphwork's API (docs/api.md), like Menus.java does at runtime. Read-only output of the designer.
// Other YAML menus, menu items, cooldowns, feeds and web sources go through Glyphwork's API (1.6),
// forms become Form.builder(...) code, the command a Paper command, open-on a listener, persist
// the player's data and plain the scene's plain view. Anything unknown becomes a "// TODO".

import { NAMED, optionsOf, parseCondition, plain } from './menu-render.js';

const IND = '    ';

/** "mein-menü" -> "MeinMenue" (a Java class name). */
export function className(id) {
  const s = String(id || 'menu').replace(/ä/g, 'ae').replace(/ö/g, 'oe').replace(/ü/g, 'ue').replace(/ß/g, 'ss')
    .replace(/Ä/g, 'Ae').replace(/Ö/g, 'Oe').replace(/Ü/g, 'Ue');
  const parts = s.split(/[^A-Za-z0-9]+/).filter(Boolean);
  let name = parts.map((p) => p[0].toUpperCase() + p.slice(1)).join('') || 'Menu';
  if (/^[0-9]/.test(name)) name = 'Menu' + name;
  return name + (/Menue?$/.test(name) ? '' : 'Menu');
}

/** A Java string literal. */
export function lit(s) {
  return '"' + String(s).replace(/\\/g, '\\\\').replace(/"/g, '\\"').replace(/\n/g, '\\n').replace(/\r/g, '')
    .replace(/\t/g, '\\t') + '"';
}

const int = (v, d) => {
  if (v == null || v === '') return d;
  const n = Number(v);
  return Number.isFinite(n) ? Math.trunc(n) : d;
};
const num = (v, d) => {
  if (v == null || v === '') return d;
  const n = Number(v);
  return Number.isFinite(n) ? n : d;
};
const list = (v) => (v == null ? [] : Array.isArray(v) ? v.map(String) : [String(v)]);
const on = (v) => v === true || v === 'true';
const dbl = (n) => (Number.isInteger(n) ? n + '.0' : String(n));

/**
 * Writes the class. Context: id (file name), shared (templates of _*.yml), target (Glyphwork version).
 * Returns the Java source.
 */
export function toJava(menu, { id = 'menu', shared = {}, target = null, lang = 'en' } = {}) {
  const g = new Gen(menu || {}, id, shared, target, lang);
  return g.run();
}

class Gen {
  constructor(menu, id, shared, target, lang) {
    this.menu = menu;
    this.lang = lang === 'de' ? 'de' : 'en';
    this.forms = new Map();     // form name -> method name
    this.id = String(id || 'menu');
    this.cls = className(this.id);
    this.target = target;
    this.templates = {};
    for (const [k, v] of Object.entries(shared || {})) this.templates[k.toLowerCase()] = v;
    for (const [k, v] of Object.entries(menu.templates || {})) this.templates[k.toLowerCase()] = v;
    this.imports = new Set(['de.flyingfinger.glyphwork.api.Scene', 'net.kyori.adventure.text.minimessage.MiniMessage']);
    this.helpers = new Set();
    this.todos = [];
    this.autoId = 0;
  }

  imp(...names) {
    for (const n of names) this.imports.add(n);
  }

  api(name) {
    this.imp('de.flyingfinger.glyphwork.api.' + name);
    return name;
  }

  todo(text) {
    if (!this.todos.includes(text)) this.todos.push(text);
  }

  // ------------------------------------------------------------------ text with placeholders

  /**
   * A Java expression for a text with placeholders: literal parts and %player%, %menu_x%, %item_k%,
   * %input%, %value% ... joined with +. view: name of the View/Click variable; item: how %item...%
   * is read (a function key -> expression) or null.
   */
  str(text, view = 'v', item = null, extra = {}) {
    const s = String(text ?? '');
    const parts = [];
    let last = 0;
    let dynamic = false;
    for (const m of s.matchAll(/%([a-z0-9_-]+(?:\|[a-z0-9_-]+)*)%/gi)) {
      if (m.index > last) parts.push(lit(s.slice(last, m.index)));
      parts.push(this.placeholder(m[1], view, item, extra));
      dynamic = true;
      last = m.index + m[0].length;
    }
    if (last < s.length || !parts.length) parts.push(lit(s.slice(last)));
    return { expr: parts.join(' + '), dynamic };
  }

  placeholder(name, view, item, extra) {
    const key = name.toLowerCase();
    if (extra[key] != null) return extra[key];
    if (key === 'player') return `${view}.player().getName()`;
    if (key === 'world') return `${view}.player().getWorld().getName()`;
    if (key === 'online') {
      this.imp('org.bukkit.Bukkit');
      return 'String.valueOf(Bukkit.getOnlinePlayers().size())';
    }
    if (key === 'time') return 'java.time.LocalTime.now().withNano(0).toString()';
    const mv = /^menu_([a-z0-9_-]+)$/.exec(key);
    if (mv) {
      this.helpers.add('vars');
      return `var(${view}, ${lit(mv[1])})`;
    }
    const it = /^item(?:_([a-z0-9_-]+))?$/.exec(key);
    if (it && item) return item(it[1] ?? '');
    this.helpers.add('placeholder');
    return `placeholder(${view}, ${lit('%' + name + '%')})`;
  }

  /** A String-valued function of the view: a literal, or "v -> ..." when it has placeholders. */
  strArg(text, view = 'v') {
    const s = this.str(text, view);
    return s.dynamic ? `${view} -> ${s.expr}` : s.expr;
  }

  /** A Component from MiniMessage text (title, tooltip, message). */
  comp(text, view = 'v', item = null, extra = {}) {
    return `MM.deserialize(${this.str(text, view, item, extra).expr})`;
  }

  /** tooltip(...) argument: a Component, or a function of the view. */
  tip(text) {
    const s = this.str(text);
    return s.dynamic ? `v -> MM.deserialize(${s.expr})` : `MM.deserialize(${s.expr})`;
  }

  color(v) {
    if (v == null || v === '') return null;
    const s = String(v).trim();
    if (/^#[0-9a-f]{6}$/i.test(s)) {
      this.imp('net.kyori.adventure.text.format.TextColor');
      return `TextColor.color(0x${s.slice(1).toUpperCase()})`;
    }
    if (NAMED[s.toLowerCase()] != null) {
      this.imp('net.kyori.adventure.text.format.NamedTextColor');
      return `NamedTextColor.${s.toUpperCase()}`;
    }
    return null;
  }

  // ------------------------------------------------------------------ conditions

  /** "%menu_x% >= 3" lines as one boolean expression (all must hold). */
  cond(conds, view = 'v', item = null) {
    const out = [];
    for (const c of list(conds)) {
      const p = parseCondition(c);
      if (!p) {
        this.todo(`condition "${c}" could not be read`);
        continue;
      }
      this.helpers.add('holds');
      out.push(`holds(${this.str(p.left, view, item).expr}, ${lit(p.op)}, ${this.str(p.right, view, item).expr})`);
    }
    return out.length ? out.join(' && ') : 'true';
  }

  visible(el, item = null) {
    return el['show-if'] != null ? `\n${IND}.visible(v -> ${this.cond(el['show-if'], 'v', item)})` : '';
  }

  // ------------------------------------------------------------------ actions

  /**
   * Statements for a list of YAML actions. ctx: { view (Click variable), item, input }; returns
   * { lines, changed, navigated }.
   */
  actions(acts, ctx = {}) {
    const view = ctx.view ?? 'c';
    const lines = [];
    let changed = false;
    let navigated = false;
    const s = (t) => this.str(t, view, ctx.item, ctx.extra || {}).expr;
    for (const raw of list(acts)) {
      const colon = raw.indexOf(':');
      const type = (colon < 0 ? raw : raw.slice(0, colon)).trim().toLowerCase();
      const arg = colon < 0 ? '' : raw.slice(colon + 1).trim();
      switch (type) {
        case 'player':
          lines.push(`${view}.player().performCommand(${s(arg.replace(/^\//, ''))});`);
          break;
        case 'console':
          this.imp('org.bukkit.Bukkit');
          lines.push(`Bukkit.dispatchCommand(Bukkit.getConsoleSender(), ${s(arg.replace(/^\//, ''))});`);
          break;
        case 'message':
          lines.push(`${view}.player().sendMessage(MM.deserialize(${s(arg)}));`);
          break;
        case 'sound': {
          const p = arg.split(/\s+/);
          lines.push(`${view}.noClickSound();`);
          lines.push(`${view}.player().playSound(${view}.player(), ${lit(p[0] || 'ui.button.click')}, ${num(p[1], 1)}f, ${num(p[2], 1)}f);`);
          break;
        }
        case 'open':
          this.helpers.add('openMenu');
          lines.push(`openMenu(${view}, ${s(arg)});`);
          navigated = true;
          break;
        case 'url':
          lines.push(`${view}.openUrl(${s(arg)});`);
          navigated = true;
          break;
        case 'back': lines.push(`${view}.back();`); navigated = true; break;
        case 'close': lines.push(`${view}.close();`); navigated = true; break;
        case 'refresh': lines.push(`${view}.reopen();`); navigated = true; break;
        case 'input': {
          const bar = arg.indexOf(' | ');
          const title = bar < 0 ? arg : arg.slice(0, bar);
          const inner = this.actions(bar < 0 ? [] : [arg.slice(bar + 3)], { ...ctx, extra: { ...(ctx.extra || {}), input: 'typed' } });
          lines.push(`${view}.prompt(${this.comp(title, view, ctx.item, ctx.extra || {})}, "", typed -> {`);
          for (const l of inner.lines) lines.push(IND + l);
          lines.push('});');
          navigated = true;
          break;
        }
        case 'require': {
          const bar = arg.indexOf(' | ');
          const test = this.cond([bar < 0 ? arg : arg.slice(0, bar)], view, ctx.item);
          const otherwise = bar < 0 ? { lines: [] } : this.actions([arg.slice(bar + 3)], ctx);
          lines.push(`if (!(${test})) {`);
          for (const l of otherwise.lines) lines.push(IND + l);
          lines.push(IND + 'return;');
          lines.push('}');
          break;
        }
        case 'set': {
          const [name, ...rest] = arg.split(/\s+/);
          this.helpers.add('vars');
          lines.push(`set(${view}, ${lit(name.toLowerCase())}, ${rest.length ? s(rest.join(' ')) : 'null'});`);
          changed = true;
          break;
        }
        case 'add': {
          const p = arg.split(/\s+/);
          const name = (p[0] || '').toLowerCase();
          let min = null, max = null;
          for (let i = 2; i + 1 < p.length; i += 2) {
            if (p[i].toLowerCase() === 'min') min = p[i + 1];
            if (p[i].toLowerCase() === 'max') max = p[i + 1];
          }
          this.helpers.add('vars');
          this.helpers.add('number');
          this.helpers.add('format');
          let e = `number(var(${view}, ${lit(name)})) + number(${s(p[1] ?? '0')})`;
          if (min != null) e = `Math.max(number(${s(min)}), ${e})`;
          if (max != null) e = `Math.min(number(${s(max)}), ${e})`;
          lines.push(`set(${view}, ${lit(name)}, format(${e}));`);
          changed = true;
          break;
        }
        case 'toggle':
          this.helpers.add('vars');
          lines.push(`set(${view}, ${lit(arg.toLowerCase())}, String.valueOf(!"true".equalsIgnoreCase(var(${view}, ${lit(arg.toLowerCase())}))));`);
          changed = true;
          break;
        case 'form': {
          const method = this.form(arg.toLowerCase());
          if (method) lines.push(`${method}(${view});`);
          else lines.push(`// TODO form "${arg}" is not in forms:`);
          navigated = true;
          break;
        }
        case 'give-item':
          this.imp('de.flyingfinger.glyphwork.api.Glyphwork');
          lines.push(`Glyphwork.get().giveMenuItem(${view}.player(), ${s(arg)});`);
          break;
        default:
          lines.push(`// TODO unknown action: ${raw}`);
      }
    }
    return { lines, changed, navigated };
  }

  /** A Consumer<Click> for actions; after changed variables the screen is drawn again (like YAML menus). */
  onClick(el, acts = el.actions, item = null) {
    const r = this.actions(acts, { view: 'c', item });
    if (el.permission != null) {
      r.lines.unshift(`if (!c.player().hasPermission(${lit(el.permission)})) {`, IND + 'return;', '}');
    }
    const cd = this.cooldownOf(el);
    if (cd) {
      const msg = el['cooldown-message'] != null ? String(el['cooldown-message'])
        : this.lang === 'de' ? '<red>Noch nicht: wieder verfügbar in %cooldown%.' : '<red>Not yet: available again in %cooldown%.';
      r.lines.unshift(
        `if (cooldown(c, ${lit(cd.key)}, ${cd.millis}L) > 0) {`,
        `${IND}c.player().sendMessage(${this.comp(msg, 'c', item, { cooldown: `duration(cooldown(c, ${lit(cd.key)}, ${cd.millis}L))` })});`,
        `${IND}return;`,
        '}',
        `Glyphwork.get().startCooldown(c.player(), ${lit(cd.key)});`);
    }
    if (r.changed && !r.navigated) r.lines.push('c.reopen();');
    return this.lambda('c', r.lines);
  }

  /**
   * cooldown: of an element as { key, millis } (key like Menus.java: cooldown-key, else menu/id), or
   * null. The key is shared with the YAML menu: both wait for the same time.
   */
  cooldownOf(el) {
    if (el.cooldown == null || el.cooldown === '') return null;
    const key = el['cooldown-key'] != null ? String(el['cooldown-key']).trim().toLowerCase()
      : el.id != null ? `${this.id}/${String(el.id).trim().toLowerCase()}` : null;
    let millis = 0;
    for (const m of String(el.cooldown).toLowerCase().matchAll(/(\d+)\s*(d|h|min|m|s)?/g)) {
      millis += Number(m[1]) * ({ d: 86400000, h: 3600000, min: 60000, m: 60000 }[m[2]] ?? 1000);
    }
    if (!key || millis < 1000) {
      this.todo(`cooldown ${el.cooldown}: needs an id or cooldown-key and a time like 30s`);
      return null;
    }
    this.helpers.add('cooldown');
    this.imp('de.flyingfinger.glyphwork.api.Glyphwork');
    return { key, millis };
  }

  /** "c -> c.close()" or a block lambda. */
  lambda(params, lines) {
    if (lines.length === 1 && !lines[0].startsWith('//') && !lines[0].startsWith('if ') && lines[0].endsWith(';')
      && !lines[0].includes('{')) {
      return `${params} -> ${lines[0].slice(0, -1)}`;
    }
    if (!lines.length) return `${params} -> { }`;
    return `${params} -> {\n${lines.map((l) => IND + l).join('\n')}\n}`;
  }

  // ------------------------------------------------------------------ templates

  /** Elements with "use:" replaced by their template (like Templates.java), others as they are. */
  expand(el, depth = 0) {
    if (!el || typeof el !== 'object') return [];
    if (el.use == null) return [el];
    const tpl = this.templates[String(el.use).toLowerCase()];
    if (tpl == null || depth >= 8) {
      this.todo(`template "${el.use}" is not in the menu (shared templates of _*.yml load in the designer's Templates tab)`);
      return [];
    }
    const values = {};
    for (const [k, v] of Object.entries(el)) if (!['use', 'x', 'y', 'show-if'].includes(k) && v != null) values[k] = v;
    const used = new Set();
    const fill = (v) => {
      if (typeof v === 'string') {
        return v.replace(/\{([a-zA-Z0-9_-]+)(?:\|([^}]*))?}/g, (m, k, d) => {
          if (values[k] != null) { used.add(k); return String(values[k]); }
          return d != null ? d : m;
        });
      }
      if (Array.isArray(v)) return v.map(fill);
      if (v && typeof v === 'object') return Object.fromEntries(Object.entries(v).map(([k, x]) => [k, fill(x)]));
      return v;
    };
    let filled = fill(tpl);
    const unused = Object.keys(values).filter((k) => !used.has(k));
    if (!Array.isArray(filled) && filled && typeof filled === 'object' && unused.length) {
      filled = { ...filled };
      for (const k of unused) filled[k] = el[k];
    }
    const dx = int(el.x, 0), dy = int(el.y, 0);
    const move = (g) => {
      const m = { ...g, x: int(g.x, 0) + dx, y: int(g.y, 0) + dy };
      if (el['show-if'] != null) m['show-if'] = [...list(el['show-if']), ...list(g['show-if'])];
      return m;
    };
    return (Array.isArray(filled) ? filled : [filled]).flatMap((g) => this.expand(move(g), depth + 1));
  }

  /** Child elements placed relative to (dx, dy), as Java expressions. */
  children(kids, dx, dy) {
    const out = [];
    for (const k of Array.isArray(kids) ? kids : []) {
      for (const e of this.expand(k)) {
        out.push(this.element({ ...e, x: int(e.x, 0) + dx, y: int(e.y, 0) + dy }));
      }
    }
    return out.filter(Boolean);
  }

  listOf(exprs) {
    if (!exprs.length) return 'List.of()';
    this.imp('java.util.List');
    return `List.of(\n${exprs.map((e) => indent(e, 1)).join(',\n')})`;
  }

  // ------------------------------------------------------------------ elements

  element(el) {
    const type = String(el.type ?? '').toLowerCase();
    const x = int(el.x, 0), y = int(el.y, 0);
    const parts = [];
    const add = (s) => { if (s) parts.push(s); };
    const font = el.font ? `.font(${lit(String(el.font).toLowerCase())})` : '';
    const tooltip = el.tooltip != null ? `.tooltip(${this.tip(el.tooltip)})` : '';
    let head;
    switch (type) {
      case 'label': {
        head = `${this.api('Label')}.of(${x}, ${y}, ${this.strArg(el.text ?? '')})`;
        add('.markup(true)');
        const c = this.color(el.color);
        if (c) add(`.color(${c})`);
        if (el.width != null) add(`.width(${int(el.width, 0)})`);
        if (el.align && String(el.align).toLowerCase() !== 'left') add(`.align(Label.Align.${String(el.align).toUpperCase()})`);
        if (on(el.shadow)) add('.shadow(true)');
        if (on(el.wrap)) add('.wrap(true)');
        if (el['line-height'] != null) add(`.lineHeight(${int(el['line-height'], 10)})`);
        for (const k of ['bold', 'italic', 'underline', 'strikethrough']) if (on(el[k])) add(`.${k}(true)`);
        add(font);
        break;
      }
      case 'button': {
        head = `${this.api('Button')}.of(${x}, ${y}, ${int(el.width, 64)}, ${int(el.height, 16)})`;
        if (el.text != null) add(`.text(${this.strArg(el.text)})`);
        add('.markup(true)');
        const tint = this.color(el.tint);
        if (tint) add(`.tint(${tint})`);
        const c = this.color(el.color ?? el['text-color']);
        if (c) add(`.color(${c})`);
        if (el.frame != null) add(`.frame(${lit(el.frame)})`);
        if (el.icon != null) add(`.icon(${this.strArg(el.icon)})`);
        if (el['head-size'] != null) add(`.headSize(${int(el['head-size'], 8)})`);
        const allowed = [];
        if (el.permission != null) allowed.push(`v.player().hasPermission(${lit(el.permission)})`);
        if (el['enabled-if'] != null) allowed.push(this.cond(el['enabled-if']));
        const cd = this.cooldownOf(el);
        const cooling = cd ? `cooldown(v, ${lit(cd.key)}, ${cd.millis}L)` : null;
        const enabled = cd ? [...allowed, `${cooling} == 0`] : allowed;
        if (enabled.length) add(`.enabled(v -> ${enabled.join(' && ')})`);
        if ((el['disabled-tooltip'] != null && allowed.length) || cd) {
          // the cooldown's countdown, else the reason it is grayed out, else the tooltip
          const tipOn = el.tooltip != null ? `MM.deserialize(${this.str(el.tooltip).expr})` : 'null';
          const off = el['disabled-tooltip'] != null && allowed.length
            ? `${allowed.join(' && ')} ? ${tipOn} : MM.deserialize(${this.str(el['disabled-tooltip']).expr})` : tipOn;
          let tipExpr = off;
          if (cd) {
            const coolTip = el['cooldown-tooltip'] != null ? String(el['cooldown-tooltip'])
              : this.lang === 'de' ? '<gray>Wieder verfügbar in %cooldown%' : '<gray>Available again in %cooldown%';
            const cond = allowed.length ? `${cooling} > 0 && ${allowed.join(' && ')}` : `${cooling} > 0`;
            tipExpr = `${cond}\n${IND}${IND}? ${this.comp(coolTip, 'v', null, { cooldown: `duration(${cooling})` })}\n${IND}${IND}: ${off}`;
          }
          add(`.tooltip(v -> ${tipExpr})`);
        } else {
          add(tooltip);
        }
        add(font);
        if (el.actions != null || cd) add(`.onClick(${this.onClick({ ...el, permission: null })})`);
        break;
      }
      case 'panel': {
        head = el.shape != null
          ? `${this.api('Panel')}.shape(${x}, ${y}, ${list(el.shape).map(lit).join(', ')})`
          : `${this.api('Panel')}.of(${x}, ${y}, ${int(el.width, 32)}, ${int(el.height, 32)})`;
        add(`.frame(${lit(el.frame ?? 'panel')})`);
        const tint = this.color(el.tint);
        if (tint) add(`.tint(${tint})`);
        add(tooltip);
        if (el.actions != null) add(`.onClick(${this.onClick(el)})`);
        break;
      }
      case 'hitbox':
        head = `${this.api('Hitbox')}.of(${x}, ${y}, ${int(el.width, 16)}, ${int(el.height, 16)})`;
        add(tooltip);
        if (el.actions != null) add(`.onClick(${this.onClick(el)})`);
        break;
      case 'icon': {
        head = `${this.api('Icon')}.of(${x}, ${y}, ${this.strArg(el.item ?? '')})`;
        if (el.count != null) add(`.count(${this.str(el.count).dynamic ? 'v -> ' + this.str(el.count).expr : 'v -> ' + lit(el.count)})`);
        if (on(el['item-tooltip'])) add('.itemTooltip(true)');
        const tint = this.color(el.tint);
        if (tint) add(`.tint(v -> ${tint})`);
        add(tooltip);
        if (el.actions != null) add(`.onClick(${this.onClick(el)})`);
        break;
      }
      case 'head': {
        head = `${this.api('Head')}.of(${x}, ${y}, ${this.strArg(el.player ?? '%player%')})`;
        add(`.size(${int(el.size, 32)})`);
        add(tooltip);
        if (el.actions != null) add(`.onClick(${this.onClick(el)})`);
        break;
      }
      case 'image': {
        head = `${this.api('Image')}.of(${x}, ${y}, ${this.strArg(el.image ?? '')})`;
        if (el.scale != null) add(`.scale(${dbl(num(el.scale, 1))})`);
        else if (el.width != null || el.height != null) add(`.size(${int(el.width, 0)}, ${int(el.height, 0)})`);
        const tint = this.color(el.tint);
        if (tint) add(`.tint(v -> ${tint})`);
        add(tooltip);
        if (el.actions != null) add(`.onClick(${this.onClick(el)})`);
        break;
      }
      case 'bar': {
        this.helpers.add('number');
        head = `${this.api('Bar')}.of(${x}, ${y}, ${int(el.width, 100)})`;
        if (int(el.height, 8) !== 8) add(`.height(${int(el.height, 8)})`);
        add(`.value(v -> number(${this.str(el.value ?? '0').expr}))`);
        add(`.max(v -> number(${this.str(el.max ?? '100').expr}))`);
        const f = this.fill(el.fill, 'Bar.ratio(number(' + this.str(el.value ?? '0').expr + '), number(' + this.str(el.max ?? '100').expr + '))');
        if (f) add(`.fill(${f})`);
        if (el.text != null) add(`.text(v -> ${this.str(el.text).expr})`);
        if (el.frame != null) add(`.frame(${lit(el.frame)})`);
        if (el.tooltip != null) add(`.tooltip(v -> MM.deserialize(${this.str(el.tooltip).expr}))`);
        add(font);
        break;
      }
      case 'list':
      case 'grid': {
        const id = String(el.id ?? type + this.autoId++);
        const items = this.items(el);
        const Cls = type === 'list' ? this.api('ListView') : this.api('Grid');
        head = type === 'list'
          ? `${Cls}.of(${lit(id)}, ${x}, ${y}, ${int(el.width, 120)}, ${int(el.rows, 4)}, ${items})`
          : `${Cls}.of(${lit(id)}, ${x}, ${y}, ${int(el.cols, 4)}, ${int(el.rows, 2)}, ${items})`;
        if (type === 'list') {
          const fromPlayers = String(el['items-from'] ?? '').toLowerCase() === 'online-players';
          const rh = int(el['row-height'], fromPlayers ? 18 : 16);
          if (rh !== 16) add(`.rowHeight(${rh})`);
          add('.markup(true)');
        } else {
          if (el.cell != null || el.size != null) add(`.cell(${int(el.cell, 18)}, ${int(el.size, 16)})`);
          if (el.frame != null) add(`.frame(${lit(el.frame)})`);
          add('.tint(e -> e.tint())');
        }
        add('.text(e -> e.text())');
        add('.color(e -> e.color())');
        add('.tooltip(e -> e.tooltip())');
        add('.icon(e -> e.icon())');
        add('.count(e -> e.count())');
        add('.selectedIf((v, e) -> e.selected())');
        add('.onClick((c, e) -> e.onClick().accept(c))');
        if (on(el['item-tooltip'])) add('.itemTooltip(true)');
        if (el['head-size'] != null) add(`.headSize(${int(el['head-size'], 8)})`);
        add(font);
        break;
      }
      case 'table': {
        const id = String(el.id ?? 'table' + this.autoId++);
        const cols = Array.isArray(el.columns) ? el.columns : [];
        head = `${this.api('Table')}.of(${lit(id)}, ${x}, ${y}, ${int(el.width, 160)}, ${int(el.rows, 4)}, ${this.items(el, cols)})`;
        for (const [i, c] of cols.entries()) {
          const align = String(c?.align ?? 'left').toUpperCase();
          add(`.column(${lit(c?.title ?? '')}, ${int(c?.width, 0)}, ${this.api('Label')}.Align.${['LEFT', 'CENTER', 'RIGHT'].includes(align) ? align : 'LEFT'}, e -> e.cell(${i}))`);
        }
        if (int(el['row-height'], 12) !== 12) add(`.rowHeight(${int(el['row-height'], 12)})`);
        if (el.header === false || el.header === 'false') add('.header(false)');
        const hc = this.color(el['header-color']);
        if (hc) add(`.headerColor(${hc})`);
        if (el.frame != null) add(`.frame(${lit(el.frame)})`);
        add('.markup(true)');
        add('.color(e -> e.color())');
        add('.tooltip(e -> e.tooltip())');
        add('.selectedIf((v, e) -> e.selected())');
        const clickable = (el.items || []).some((i) => i && i.actions != null) || (el.item && el.item.actions != null);
        if (clickable) add('.onClick((c, e) -> e.onClick().accept(c))');
        add(font);
        break;
      }
      case 'slider': {
        const v = String(el.var ?? 'value').toLowerCase();
        this.helpers.add('vars');
        this.helpers.add('number');
        this.helpers.add('format');
        head = `${this.api('Slider')}.of(${x}, ${y}, ${int(el.width, 100)}, ${dbl(num(el.min, 0))}, ${dbl(num(el.max, 10))}, ${dbl(num(el.step, 1))})`;
        add(`.value(v -> number(var(v, ${lit(v)})))`);
        const r = this.actions(el.actions, { view: 'c' });
        add(`.onChange(${this.lambda('(c, value)', [`set(c, ${lit(v)}, format(value));`, ...r.lines])})`);
        const tint = this.color(el.tint);
        if (tint) add(`.tint(${tint})`);
        if (el.tooltip != null) add(`.tooltip((v, value) -> ${this.comp(el.tooltip, 'v', null, { value: 'format(value)' })})`);
        break;
      }
      case 'checkbox': {
        const v = String(el.var ?? 'option').toLowerCase();
        this.helpers.add('vars');
        head = `${this.api('Checkbox')}.of(${x}, ${y})`;
        if (el.text != null) add(`.text(${this.strArg(el.text)})`);
        const c = this.color(el.color);
        if (c) add(`.color(v -> ${c})`);
        add(`.checked(v -> "true".equalsIgnoreCase(var(v, ${lit(v)})))`);
        const r = this.actions(el.actions, { view: 'c' });
        add(`.onChange(${this.lambda('(c, checked)', [`set(c, ${lit(v)}, String.valueOf(checked));`, ...r.lines])})`);
        if (el.tooltip != null) add(`.tooltip(v -> ${this.comp(el.tooltip)})`);
        add(font);
        break;
      }
      case 'choice':
      case 'segments': {
        const v = String(el.var ?? 'mode').toLowerCase();
        const opts = optionsOf(el.options);
        const ids = Object.keys(opts);
        this.helpers.add('vars');
        const Cls = type === 'choice' ? this.api('Choice') : this.api('Segments');
        head = `${Cls}.of(${x}, ${y}, ${int(el.width, type === 'choice' ? 80 : 120)}, ${ids.map(lit).join(', ')})`;
        if (int(el.height, 16) !== 16) add(`.height(${int(el.height, 16)})`);
        if (ids.some((i) => plain(opts[i]) !== i)) {
          this.imp('java.util.Map');
          add(`.text(id -> Map.of(${ids.map((i) => `${lit(i)}, ${lit(plain(opts[i]))}`).join(', ')}).getOrDefault(id, id))`);
        }
        add(`.selected(v -> var(v, ${lit(v)}))`);
        const tint = this.color(el.tint);
        if (tint) add(`.tint(v -> ${tint})`);
        const st = this.color(el['selected-tint']);
        if (st && type === 'segments') add(`.selectedTint(${st})`);
        const r = this.actions(el.actions, { view: 'c' });
        add(`.onChange(${this.lambda('(c, id)', [`set(c, ${lit(v)}, id);`, ...r.lines])})`);
        if (el.tooltip != null) {
          if (type === 'segments') {
            this.imp('java.util.Map');
            const t = String(el.tooltip);
            add(`.tooltip(id -> MM.deserialize(${lit(t)}.replace("%option%", Map.of(${ids.map((i) => `${lit(i)}, ${lit(plain(opts[i]))}`).join(', ')}).getOrDefault(id, id))))`);
          } else {
            add(`.tooltip(v -> ${this.comp(el.tooltip)})`);
          }
        }
        add(font);
        break;
      }
      case 'stepper': {
        const v = String(el.var ?? 'amount').toLowerCase();
        this.helpers.add('vars');
        this.helpers.add('number');
        this.helpers.add('format');
        head = `${this.api('Stepper')}.of(${x}, ${y}, ${int(el.width, 64)}, ${dbl(num(el.min, 0))}, ${dbl(num(el.max, 10))}, ${dbl(num(el.step, 1))})`;
        add(`.value(v -> number(var(v, ${lit(v)})))`);
        const r = this.actions(el.actions, { view: 'c' });
        add(`.onChange(${this.lambda('(c, value)', [`set(c, ${lit(v)}, format(value));`, ...r.lines])})`);
        if (el.text != null) add(`.text(value -> ${this.str(plain(el.text), 'v', null, { value: 'format(value)' }).expr})`);
        const tint = this.color(el.tint);
        if (tint) add(`.tint(${tint})`);
        if (el.tooltip != null) add(`.tooltip(v -> ${this.comp(el.tooltip)})`);
        add(font);
        break;
      }
      case 'badge': {
        head = `${this.api('Badge')}.of(${x}, ${y}, v -> ${this.str(el.text ?? '').expr})`;
        const c = this.color(el.color);
        if (c) add(`.color(v -> ${c})`);
        const tc = this.color(el['text-color']);
        if (tc) add(`.textColor(${tc})`);
        if (el['hide-zero'] === false || el['hide-zero'] === 'false') add('.hideZero(false)');
        if (el.tooltip != null) add(`.tooltip(v -> ${this.comp(el.tooltip)})`);
        break;
      }
      case 'chart': {
        this.helpers.add('number');
        this.imp('java.util.List', 'java.util.ArrayList');
        const values = Array.isArray(el.values) ? el.values.map(String) : String(el.values ?? '').split(',').map((s) => s.trim()).filter(Boolean);
        const labels = el.labels == null ? [] : (Array.isArray(el.labels) ? el.labels.map(String) : String(el.labels).split(',').map((s) => s.trim()));
        head = `${this.api('Chart')}.of(${x}, ${y}, ${int(el.width, 120)}, ${int(el.height, 48)})`;
        const valueExprs = values.map((s) => this.str(s).expr);
        add(`.values(v -> {\n${IND}List<Double> out = new ArrayList<>();\n${IND}for (String s : List.of(${valueExprs.join(', ')})) {\n${IND}${IND}for (String part : s.split("[,;\\\\s]+")) {\n${IND}${IND}${IND}if (!part.isBlank()) {\n${IND}${IND}${IND}${IND}out.add(number(part));\n${IND}${IND}${IND}}\n${IND}${IND}}\n${IND}}\n${IND}return out;\n})`);
        if (labels.length) add(`.labels(v -> List.of(${labels.map((s) => this.str(s).expr).join(', ')}))`);
        if (el.max != null && el.max !== '') add(`.max(v -> number(${this.str(el.max).expr}))`);
        const f = this.fill(el.fill, 'share', true);
        if (f) add(`.fill(${f})`);
        if (el.gap != null) add(`.gap(${int(el.gap, 1)})`);
        if (el.frame != null) add(`.frame(${lit(el.frame)})`);
        if (el.tooltip != null) {
          // %label% and %value% of column i (one value per entry of values:)
          this.helpers.add('format');
          const at = (exprs, wrap) => (exprs.length ? `(i < ${exprs.length} ? ${wrap(`List.of(${exprs.join(', ')}).get(i)`)} : "")` : '""');
          const extra = {
            label: at(labels.map((s) => this.str(s).expr), (e) => e),
            value: at(valueExprs, (e) => `format(number(${e}))`),
          };
          add(`.tooltip((v, i) -> MM.deserialize(${this.str(el.tooltip, 'v', null, extra).expr}))`);
        }
        break;
      }
      case 'tabs': {
        const id = String(el.id ?? 'tabs' + this.autoId++);
        head = `${this.api('Tabs')}.of(${lit(id)}, ${x}, ${y}, ${int(el.width, 160)}, ${int(el.height, 100)})`;
        if (el.frame != null) add(`.frame(${lit(el.frame)})`);
        const it = this.color(el['inactive-tint']);
        if (it) add(`.inactiveTint(${it})`);
        if (el.var != null) {
          this.helpers.add('vars');
          const v = String(el.var).toLowerCase();
          add(`.selected(v -> var(v, ${lit(v)}))`);
          add(`.onChange((c, tab) -> set(c, ${lit(v)}, tab))`);
        }
        for (const [i, tb] of (Array.isArray(el.tabs) ? el.tabs : []).entries()) {
          const tid = String(tb?.id ?? 'tab' + (i + 1)).trim().toLowerCase();
          const kids = this.children(tb?.elements, x, y + 16);
          add(`.tab(${lit(tid)}, ${lit(tb?.title ?? tid)}, ${tb?.icon != null ? lit(tb.icon) : 'null'}, ${this.listOf(kids)})`);
        }
        add(font);
        break;
      }
      case 'scroll': {
        const id = String(el.id ?? 'scroll' + this.autoId++);
        const kids = this.children(el.elements, x, y);
        head = `${this.api('Scroll')}.of(${lit(id)}, ${x}, ${y}, ${int(el.width, 120)}, ${int(el.height, 80)}, ${this.listOf(kids)})`;
        if (el.step != null) add(`.step(${int(el.step, 18)})`);
        if (el.frame != null) add(`.frame(${lit(el.frame)})`);
        break;
      }
      case 'section': {
        const id = String(el.id ?? 'section' + this.autoId++).trim().toLowerCase();
        const kids = this.children(el.elements, x, y + 16);
        head = `${this.api('Section')}.of(${lit(id)}, ${x}, ${y}, ${int(el.width, 160)}, ${int(el.height, 80)}, ${this.listOf(kids)})`;
        if (el.title != null) add(`.title(${this.strArg(el.title)})`);
        const group = el.group != null && String(el.group).trim() ? String(el.group).trim().toLowerCase() : null;
        if (group) add(`.group(${lit(group)})`);
        if (on(el.open)) add('.startOpen(true)');
        if (el.var != null) {
          this.helpers.add('vars');
          const v = String(el.var).toLowerCase();
          if (group) {
            add(`.open(v -> var(v, ${lit(v)}).equalsIgnoreCase(${lit(id)}))`);
            add(`.onToggle((c, open) -> set(c, ${lit(v)}, open ? ${lit(id)} : ""))`);
          } else {
            add(`.open(v -> "true".equalsIgnoreCase(var(v, ${lit(v)})))`);
            add(`.onToggle((c, open) -> set(c, ${lit(v)}, String.valueOf(open)))`);
          }
        }
        if (el.frame != null) add(`.frame(${lit(el.frame)})`);
        const tint = this.color(el.tint);
        if (tint) add(`.tint(${tint})`);
        add(font);
        break;
      }
      default:
        return `// TODO element of type "${el.type}" is not known`;
    }

    add(this.visible(el).trim());
    return head + parts.map((p) => '\n' + IND + p.replace(/\n/g, '\n' + IND)).join('');
  }

  /** fill: one color, or steps by share in percent ({0: red, 25: gold}). */
  fill(fill, shareExpr, chart = false) {
    if (fill == null) return null;
    if (typeof fill === 'object' && !Array.isArray(fill)) {
      const steps = Object.entries(fill).map(([k, v]) => [Number(String(k).replace(/%$/, '')), this.color(v)])
        .filter(([k, c]) => Number.isFinite(k) && c).sort((a, b) => b[0] - a[0]);
      if (!steps.length) return null;
      // the highest step at or below the share wins; below all steps the lowest
      const pct = chart ? '100 * share' : `100 * ${shareExpr}`;
      const chain = steps.slice(0, -1).map(([k, c]) => `${pct} >= ${k} ? ${c} : `).join('') + steps.at(-1)[1];
      return chart ? `(v, share) -> ${chain}` : `v -> ${chain}`;
    }
    const c = this.color(fill);
    return c ? (chart ? `(v, share) -> ${c}` : c) : null;
  }

  /**
   * The items of a list, grid or table as a function of the view: fixed entries, then those of
   * items-from (online players and worlds; feeds and web sources are left to you).
   */
  items(el, cols = null) {
    this.helpers.add('entry');
    this.imp('java.util.List', 'java.util.ArrayList');
    const lines = ['List<Entry> out = new ArrayList<>();'];
    const entry = (def, view, item, indent) => {
      const cells = cols ? (Array.isArray(def.cells) ? def.cells.map(String) : cols.map((c) => String(c?.value ?? ''))) : null;
      const s = (t) => this.str(t, view, item).expr;
      const color = this.color(def.color) ?? 'NamedTextColor.WHITE';
      if (!this.color(def.color)) this.imp('net.kyori.adventure.text.format.NamedTextColor');
      const tint = this.color(def.tint) ?? 'null';
      const r = this.actions(def.actions, { view: 'c', item });
      if (r.changed && !r.navigated) r.lines.push('c.reopen();');
      const args = [
        s(def.text ?? (item ? '%item%' : '')),
        def.icon != null ? s(def.icon) : 'null',
        def.count != null ? s(def.count) : 'null',
        color,
        tint,
        def.tooltip != null ? `MM.deserialize(${s(def.tooltip)})` : 'null',
        def['selected-if'] != null ? this.cond(def['selected-if'], view, item) : 'false',
        cells ? `List.of(${cells.map((c) => s(c)).join(', ')})` : 'List.of()',
        this.lambda('c', r.lines),
      ];
      let stmt = `out.add(new Entry(${args.join(', ')}));`;
      const guards = [];
      if (def.permission != null) guards.push(`${view}.player().hasPermission(${lit(def.permission)})`);
      if (def['show-if'] != null) guards.push(this.cond(def['show-if'], view, item));
      if (guards.length) stmt = `if (${guards.join(' && ')}) {\n${IND}${stmt.replace(/\n/g, '\n' + IND)}\n}`;
      return stmt.split('\n').map((l) => indent + l);
    };
    for (const def of el.items || []) if (def && typeof def === 'object') lines.push(...entry(def, 'v', null, ''));
    const from = String(el['items-from'] ?? '').trim();
    if (from) {
      const def = el.item && typeof el.item === 'object' ? el.item : {};
      const src = from.toLowerCase();
      if (src === 'online-players') {
        this.imp('org.bukkit.Bukkit', 'org.bukkit.entity.Player');
        const item = (k) => ({ '': 'p.getName()', name: 'p.getName()', uuid: 'p.getUniqueId().toString()', world: 'p.getWorld().getName()',
          icon: '"head:" + p.getName()', head: '"head:" + p.getName()' }[k] ?? lit('%item_' + k + '%'));
        lines.push('for (Player p : Bukkit.getOnlinePlayers()) {', ...entry(def, 'v', item, IND), '}');
      } else if (src === 'worlds') {
        this.imp('org.bukkit.Bukkit', 'org.bukkit.World');
        const item = (k) => ({ '': 'w.getName()', name: 'w.getName()', players: 'String.valueOf(w.getPlayers().size())',
          environment: 'w.getEnvironment().name().toLowerCase()', icon: '"grass_block"' }[k] ?? lit('%item_' + k + '%'));
        lines.push('for (World w : Bukkit.getWorlds()) {', ...entry(def, 'v', item, IND), '}');
      } else if (/^(rss|web):/i.test(from)) {
        // loaded and cached by Glyphwork like the YAML menu does (feeds: / web: of config.yml)
        this.imp('de.flyingfinger.glyphwork.api.Glyphwork', 'java.util.Map');
        const call = /^rss:/i.test(from) ? `Glyphwork.get().feed(v, ${lit(from.slice(4).trim())})` : `Glyphwork.get().web(v, ${lit(from.slice(4).trim())})`;
        const item = (k) => `e.getOrDefault(${lit(k)}, "")`;
        lines.push(`for (Map<String, String> e : ${call}) {`, ...entry(def, 'v', item, IND), '}');
      } else {
        lines.push(`// TODO items-from "${from}": add one Entry per entry of your own source here`);
        this.todo(`items-from: ${from}`);
      }
    }
    lines.push('return out;');
    return `v -> {\n${lines.map((l) => IND + l).join('\n')}\n}`;
  }

  /** The method that opens form `name` (written once), or null if the menu has no such form. */
  form(name) {
    if (this.forms.has(name)) return this.forms.get(name).method;
    const def = this.menu.forms && typeof this.menu.forms === 'object' ? this.menu.forms[name] : null;
    if (!def || typeof def !== 'object') {
      this.todo(`form: ${name} (not in forms:)`);
      return null;
    }
    const method = className(name).replace(/Menue?$/, '').replace(/^./, (ch) => ch.toLowerCase()) + 'Form';
    this.forms.set(name, { method, code: null });
    this.imp('de.flyingfinger.glyphwork.api.Form', 'de.flyingfinger.glyphwork.api.Click');
    this.helpers.add('vars');
    const b = [`Form.builder(${this.comp(def.title ?? name, 'c')})`];
    if (def.width != null) b.push(`.width(${int(def.width, 200)})`);
    if (def.ok != null || def.cancel != null) {
      b.push(`.buttons(${def.ok != null ? this.comp(def.ok, 'c') : 'null'}, ${def.cancel != null ? this.comp(def.cancel, 'c') : 'null'})`);
    }
    const store = [];
    (Array.isArray(def.fields) ? def.fields : []).forEach((f, i) => {
      const key = `f${i}`;
      const v = String(f?.var ?? key).toLowerCase();
      const label = this.comp(f?.label ?? v, 'c');
      switch (String(f?.type ?? 'text').toLowerCase()) {
        case 'checkbox':
          b.push(`.checkbox(${lit(key)}, ${label}, "true".equalsIgnoreCase(var(c, ${lit(v)})))`);
          store.push(`set(c, ${lit(v)}, String.valueOf(values.checked(${lit(key)})));`);
          break;
        case 'slider':
          this.helpers.add('number');
          this.helpers.add('format');
          b.push(`.slider(${lit(key)}, ${label}, ${dbl(num(f.min, 0))}, ${dbl(num(f.max, 10))}, ${dbl(num(f.step, 1))}, number(var(c, ${lit(v)})))`);
          store.push(`set(c, ${lit(v)}, format(values.number(${lit(key)})));`);
          break;
        case 'choice': {
          const opts = optionsOf(f.options);
          b.push(`.choice(${lit(key)}, ${label}, var(c, ${lit(v)})${Object.keys(opts).map((o) => `,\n${IND}${IND}${IND}${IND}Form.option(${lit(o)}, ${this.comp(opts[o], 'c')})`).join('')})`);
          store.push(`set(c, ${lit(v)}, values.choice(${lit(key)}));`);
          break;
        }
        default: {
          const max = int(f['max-length'], 100);
          this.helpers.add('limit');
          b.push(`.text(${lit(key)}, ${label}, limit(var(c, ${lit(v)}), ${max}), ${max}, ${int(f.lines, 1)})`);
          // like the YAML menu: one line, no "/" or "%" (the value may end up in commands)
          store.push(`set(c, ${lit(v)}, values.text(${lit(key)}).replaceAll("[\\r\\n]+", " ").replace("/", "").replace("%", ""));`);
        }
      }
    });
    b.push('.build()');
    const r = this.actions(def.actions, { view: 'c' });
    const code = [
      `/** The form "${name}" (YAML forms:): fields start with the variables, OK stores them; then the screen is shown again. */`,
      `private static void ${method}(Click c) {`,
      `${IND}c.form(${b.join('\n' + IND + IND + IND)},`,
      `${IND}${IND}values -> {`,
      ...store.map((l) => IND + IND + IND + l),
      ...r.lines.map((l) => IND + IND + IND + l),
      `${IND}${IND}});`,
      '}',
    ];
    this.forms.get(name).code = code.join('\n');
    return method;
  }

  /** Names of the variables kept with the player ("persist: true" = all, or a list). */
  persist() {
    const m = this.menu;
    const vars = m.variables && typeof m.variables === 'object' ? Object.keys(m.variables).map((k) => k.toLowerCase()) : [];
    if (m.persist === true || m.persist === 'true') return vars;
    return list(m.persist === false || m.persist === 'false' ? [] : m.persist).map((n) => n.trim().toLowerCase()).filter((n) => vars.includes(n));
  }

  /** .plain(...) / .plainColumns(n) for "plain:" (the menu's own plain view), or null. */
  plainView() {
    const raw = this.menu.plain;
    if (raw == null) return null;
    const els = Array.isArray(raw) ? raw : raw && typeof raw === 'object' ? raw.elements : null;
    const kids = this.children(Array.isArray(els) ? els : [], 0, 0);
    const out = [`.plain(${this.listOf(kids)})`];
    const cols = raw && !Array.isArray(raw) ? int(raw.columns, 0) : 0;
    if (cols) out.push(`.plainColumns(${cols})`);
    return out;
  }

  /**
   * registerTriggers(plugin) for "open-on:": open on join (after the resource pack, like the YAML
   * menu) and the menu item (given on join, opens the menu, kept on drop and death).
   */
  triggers() {
    const on = this.menu['open-on'];
    if (!on || typeof on !== 'object') return null;
    const j = String(on.join ?? 'false').trim().toLowerCase();
    const join = ['true', 'yes', 'always', 'first'].includes(j);
    const firstOnly = j === 'first';
    let item = null;
    if (typeof on.item === 'string') item = { material: on.item, slot: 8, give: 'join', keep: true, lore: [] };
    else if (on.item && typeof on.item === 'object') {
      item = { material: on.item.material ?? 'compass', name: on.item.name, lore: list(on.item.lore), slot: int(on.item.slot, 8),
        give: String(on.item.give ?? 'join').toLowerCase(), keep: !(on.item.keep === false || on.item.keep === 'false') };
    }
    if (!join && !item) return null;
    this.imp('org.bukkit.plugin.java.JavaPlugin', 'org.bukkit.entity.Player', 'org.bukkit.event.EventHandler',
      'org.bukkit.event.Listener', 'org.bukkit.event.player.PlayerJoinEvent', 'de.flyingfinger.glyphwork.api.Glyphwork');
    const L = [];
    const add = (...l) => L.push(...l);
    add(`/** Registers "open-on:" of the YAML menu; call it in your plugin's onEnable. */`);
    add('public static void registerTriggers(JavaPlugin plugin) {');
    add(`${IND}plugin.getServer().getPluginManager().registerEvents(new Triggers(plugin), plugin);`);
    add('}');
    add('');
    add('private static final class Triggers implements Listener {');
    add('');
    add(`${IND}private final JavaPlugin plugin;`);
    if (join) {
      this.imp('java.util.Map', 'java.util.HashMap', 'java.util.UUID', 'org.bukkit.scheduler.BukkitTask',
        'org.bukkit.event.player.PlayerResourcePackStatusEvent', 'org.bukkit.event.player.PlayerQuitEvent');
      add(`${IND}/** Players whose screen opens once their resource pack is there (at the latest after 30 s). */`);
      add(`${IND}private final Map<UUID, BukkitTask> waiting = new HashMap<>();`);
    }
    if (item) {
      this.imp('org.bukkit.NamespacedKey', 'org.bukkit.Material', 'org.bukkit.inventory.ItemStack', 'org.bukkit.inventory.meta.ItemMeta',
        'org.bukkit.persistence.PersistentDataType', 'org.bukkit.event.block.Action', 'org.bukkit.event.player.PlayerInteractEvent',
        'net.kyori.adventure.text.format.TextDecoration');
      add(`${IND}/** Marks the menu item, so that it is found again (also after restarts). */`);
      add(`${IND}private final NamespacedKey marker;`);
      if (item.keep) {
        this.imp('java.util.Map', 'java.util.HashMap', 'java.util.UUID', 'org.bukkit.event.player.PlayerDropItemEvent',
          'org.bukkit.event.entity.PlayerDeathEvent', 'org.bukkit.event.player.PlayerRespawnEvent');
        add(`${IND}private final Map<UUID, Boolean> diedWithItem = new HashMap<>();`);
      }
    }
    add('');
    add(`${IND}Triggers(JavaPlugin plugin) {`);
    add(`${IND}${IND}this.plugin = plugin;`);
    if (item) add(`${IND}${IND}this.marker = new NamespacedKey(plugin, ${lit('menu-item/' + this.id.replace(/[^a-z0-9._-]/g, '_'))});`);
    add(`${IND}}`);
    add('');
    add(`${IND}@EventHandler`);
    add(`${IND}public void onJoin(PlayerJoinEvent event) {`);
    add(`${IND}${IND}Player p = event.getPlayer();`);
    const gives = item && !['no', 'false', 'never'].includes(item.give);
    if ((gives && item.give === 'first') || firstOnly) add(`${IND}${IND}boolean first = !p.hasPlayedBefore();`);
    if (gives && item.give === 'first') {
      add(`${IND}${IND}if (first) {`, `${IND}${IND}${IND}giveItem(p);`, `${IND}${IND}}`);
    } else if (gives) {
      add(`${IND}${IND}giveItem(p);`);
    }
    if (join) {
      if (firstOnly) add(`${IND}${IND}if (!first) {`, `${IND}${IND}${IND}return;`, `${IND}${IND}}`);
      add(`${IND}${IND}// the screen needs Glyphwork's resource pack: open it when the pack is there (or after 30 s)`);
      add(`${IND}${IND}waiting.put(p.getUniqueId(), plugin.getServer().getScheduler().runTaskLater(plugin, () -> open(p), 20 * 30));`);
      add(`${IND}}`);
      add('');
      add(`${IND}@EventHandler`);
      add(`${IND}public void onPack(PlayerResourcePackStatusEvent event) {`);
      add(`${IND}${IND}if (event.getStatus() == PlayerResourcePackStatusEvent.Status.ACCEPTED
${IND}${IND}${IND}${IND}|| event.getStatus() == PlayerResourcePackStatusEvent.Status.DOWNLOADED
${IND}${IND}${IND}${IND}|| !waiting.containsKey(event.getPlayer().getUniqueId())) {`);
      add(`${IND}${IND}${IND}return;`);
      add(`${IND}${IND}}`);
      add(`${IND}${IND}Player p = event.getPlayer();`);
      add(`${IND}${IND}plugin.getServer().getScheduler().runTaskLater(plugin, () -> open(p), 20);`);
      add(`${IND}}`);
      add('');
      add(`${IND}@EventHandler`);
      add(`${IND}public void onQuit(PlayerQuitEvent event) {`);
      add(`${IND}${IND}BukkitTask t = waiting.remove(event.getPlayer().getUniqueId());`);
      add(`${IND}${IND}if (t != null) {`);
      add(`${IND}${IND}${IND}t.cancel();`);
      add(`${IND}${IND}}`);
      add(`${IND}}`);
      add('');
      add(`${IND}private void open(Player p) {`);
      add(`${IND}${IND}BukkitTask t = waiting.remove(p.getUniqueId());`);
      add(`${IND}${IND}if (t != null) {`);
      add(`${IND}${IND}${IND}t.cancel();`);
      add(`${IND}${IND}}`);
      add(`${IND}${IND}if (p.isOnline()) {`);
      add(`${IND}${IND}${IND}Glyphwork.get().open(p, scene());`);
      add(`${IND}${IND}}`);
      add(`${IND}}`);
    } else {
      add(`${IND}}`);
    }
    if (item) {
      const deco = (t) => `MM.deserialize(${lit(t)}).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)`;
      add('');
      add(`${IND}@EventHandler`);
      add(`${IND}public void onUse(PlayerInteractEvent event) {`);
      add(`${IND}${IND}if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK || !isMenuItem(event.getItem())) {`);
      add(`${IND}${IND}${IND}return;`);
      add(`${IND}${IND}}`);
      add(`${IND}${IND}event.setCancelled(true);                 // the item only opens the menu`);
      add(`${IND}${IND}Glyphwork.get().open(event.getPlayer(), scene());`);
      add(`${IND}}`);
      if (item.keep) {
        add('');
        add(`${IND}@EventHandler(ignoreCancelled = true)`);
        add(`${IND}public void onDrop(PlayerDropItemEvent event) {`);
        add(`${IND}${IND}if (isMenuItem(event.getItemDrop().getItemStack())) {`);
        add(`${IND}${IND}${IND}event.setCancelled(true);`);
        add(`${IND}${IND}}`);
        add(`${IND}}`);
        add('');
        add(`${IND}@EventHandler`);
        add(`${IND}public void onDeath(PlayerDeathEvent event) {`);
        add(`${IND}${IND}if (event.getDrops().removeIf(this::isMenuItem)) {`);
        add(`${IND}${IND}${IND}diedWithItem.put(event.getEntity().getUniqueId(), true);`);
        add(`${IND}${IND}}`);
        add(`${IND}}`);
        add('');
        add(`${IND}@EventHandler`);
        add(`${IND}public void onRespawn(PlayerRespawnEvent event) {`);
        add(`${IND}${IND}if (diedWithItem.remove(event.getPlayer().getUniqueId()) != null) {`);
        add(`${IND}${IND}${IND}plugin.getServer().getScheduler().runTask(plugin, () -> giveItem(event.getPlayer()));`);
        add(`${IND}${IND}}`);
        add(`${IND}}`);
      }
      add('');
      add(`${IND}/** Gives the menu item (hotbar slot ${item.slot}) unless the player carries it already. */`);
      add(`${IND}private void giveItem(Player p) {`);
      add(`${IND}${IND}for (ItemStack i : p.getInventory().getContents()) {`);
      add(`${IND}${IND}${IND}if (isMenuItem(i)) {`);
      add(`${IND}${IND}${IND}${IND}return;`);
      add(`${IND}${IND}${IND}}`);
      add(`${IND}${IND}}`);
      add(`${IND}${IND}ItemStack item = new ItemStack(Material.${String(item.material).replace(/^minecraft:/i, '').toUpperCase()});`);
      add(`${IND}${IND}ItemMeta meta = item.getItemMeta();`);
      if (item.name != null) add(`${IND}${IND}meta.displayName(${deco(item.name)});`);
      if (item.lore.length) {
        this.imp('java.util.List');
        add(`${IND}${IND}meta.lore(List.of(${item.lore.map(deco).join(', ')}));`);
      }
      add(`${IND}${IND}meta.getPersistentDataContainer().set(marker, PersistentDataType.STRING, ${lit(this.id)});`);
      add(`${IND}${IND}item.setItemMeta(meta);`);
      add(`${IND}${IND}ItemStack there = p.getInventory().getItem(${item.slot});`);
      add(`${IND}${IND}if (there == null || there.getType().isAir()) {`);
      add(`${IND}${IND}${IND}p.getInventory().setItem(${item.slot}, item);`);
      add(`${IND}${IND}} else {`);
      add(`${IND}${IND}${IND}p.getInventory().addItem(item).values().forEach(rest -> p.getWorld().dropItemNaturally(p.getLocation(), rest));`);
      add(`${IND}${IND}}`);
      add(`${IND}}`);
      add('');
      add(`${IND}private boolean isMenuItem(ItemStack item) {`);
      add(`${IND}${IND}return item != null && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(marker);`);
      add(`${IND}}`);
    }
    add('}');
    return L.join('\n');
  }

  /** registerCommand(plugin) for the menu's command: (Paper's command API). */
  command() {
    const m = this.menu;
    if (m.command == null || String(m.command).trim() === '') return null;
    this.imp('org.bukkit.plugin.java.JavaPlugin', 'io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents',
      'org.bukkit.entity.Player', 'de.flyingfinger.glyphwork.api.Glyphwork', 'java.util.List');
    const name = String(m.command).trim().toLowerCase();
    const aliases = list(m.aliases).map((a) => lit(String(a).trim().toLowerCase()));
    const desc = m.description != null ? String(m.description) : `Opens ${m.title != null ? plain(String(m.title)) : this.id}`;
    const perm = m.permission != null ? [`${IND}${IND}${IND}${IND}if (!player.hasPermission(${lit(m.permission)})) {`, `${IND}${IND}${IND}${IND}${IND}return;`, `${IND}${IND}${IND}${IND}}`] : [];
    return [
      `/** Registers /${name} (YAML "command:"); call it in your plugin's onEnable. */`,
      'public static void registerCommand(JavaPlugin plugin) {',
      `${IND}plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event ->`,
      `${IND}${IND}event.registrar().register(${lit(name)}, ${lit(desc)}, List.of(${aliases.join(', ')}), (source, args) -> {`,
      `${IND}${IND}${IND}if (source.getSender() instanceof Player player) {`,
      ...perm,
      `${IND}${IND}${IND}${IND}Glyphwork.get().open(player, scene());`,
      `${IND}${IND}${IND}}`,
      `${IND}${IND}}));`,
      '}',
    ].join('\n');
  }

  // ------------------------------------------------------------------ the class

  run() {
    const m = this.menu;
    const w = int(m.width, 176), h = int(m.height, 96);
    const chain = [];
    const add = (s) => chain.push(s);
    add(`.title(${this.str(m.title ?? this.id).dynamic ? 'v -> ' + this.comp(m.title ?? this.id) : this.comp(m.title ?? this.id)})`);
    if (m['exit-label'] != null) add(`.exitLabel(MM.deserialize(${lit(m['exit-label'])}))`);
    if (m.refresh != null) {
      this.imp('java.time.Duration');
      add(`.refresh(Duration.ofMillis(${Math.round(num(m.refresh, 5) * 1000)}))`);
    }
    if (m.font) add(`.font(${lit(String(m.font).toLowerCase())})`);
    if (m['click-sound'] != null) {
      const cs = String(m['click-sound']).trim();
      if (!cs || /^(none|off)$/i.test(cs)) add('.clickSound(null)');
      else {
        const p = cs.split(/\s+/);
        this.imp('net.kyori.adventure.sound.Sound', 'net.kyori.adventure.key.Key');
        add(`.clickSound(Sound.sound(Key.key(${lit(p[0].toLowerCase())}), Sound.Source.UI, ${num(p[1], 1)}f, ${num(p[2], 1)}f))`);
      }
    }
    if (m['on-open'] != null) {
      const r = this.actions(m['on-open'], { view: 'c' });
      add(`.onOpen(${this.lambda('c', r.lines)})`);
    }
    if (m['on-close'] != null) {
      const r = this.actions(m['on-close'], { view: 'c' });
      add(`.onClose(${this.lambda('c', r.lines)})`);
    }
    const bg = m.background == null ? 'panel' : String(m.background);
    if (bg.toLowerCase() === 'panel') add('.background()');
    else if (bg.toLowerCase() !== 'none') add(`.add(${this.api('Panel')}.of(0, 0, ${w}, ${h}).frame(${lit(bg)}))`);
    for (const el of m.elements || []) {
      for (const e of this.expand(el)) add(`.add(${this.element(e)})`);
    }
    if (m.permission != null && m.command == null) this.todo(`permission ${m.permission}: check it before you open the screen`);
    const plainView = this.plainView();
    if (plainView) chain.push(...plainView);

    const body = [];
    body.push(`/** Builds the screen once; show it with {@code Glyphwork.get().open(player, ${this.cls}.scene())}. */`);
    body.push('public static Scene scene() {');
    body.push(`${IND}return Scene.builder(${lit('myplugin:' + this.id)}, ${w}, ${h})`);
    for (const c of chain) body.push(IND + IND + c.replace(/\n/g, '\n' + IND + IND));
    body.push(`${IND}${IND}.build();`);
    body.push('}');

    if (this.helpers.has('vars')) this.imp('java.util.Map');
    if (this.helpers.has('vars') && this.persist().length) this.imp('java.util.Set');
    const command = this.command();
    const triggers = this.triggers();
    const helpers = this.helperCode();
    const out = [];
    out.push(`// ${this.cls}.java: the menu "${this.id}" built with Glyphwork's Java API (generated by the menu designer`);
    out.push(`// for Glyphwork ${this.target || 'latest'}; compile against glyphwork-api, see docs/api.md).`);
    if (this.todos.length) {
      out.push('//');
      out.push('// Not covered by the API, left for you (see "TODO" below):');
      for (const t of this.todos) out.push(`//  - ${t}`);
    }
    out.push('package com.example.menus;');
    out.push('');
    for (const i of [...this.imports].sort()) out.push(`import ${i};`);
    out.push('');
    out.push(`public final class ${this.cls} {`);
    out.push('');
    out.push(`${IND}private static final MiniMessage MM = MiniMessage.miniMessage();`);
    if (this.helpers.has('vars')) {
      const vars = m.variables && typeof m.variables === 'object' ? Object.entries(m.variables) : [];
      out.push(`${IND}/** Start values of the menu's variables (YAML "variables:"). */`);
      out.push(`${IND}private static final Map<String, String> DEFAULTS = Map.of(${vars.map(([k, v]) => `${lit(String(k).toLowerCase())}, ${lit(v ?? '')}`).join(', ')});`);
      if (this.persist().length) {
        out.push(`${IND}/** Variables kept with the player across logouts and restarts (YAML "persist:"). */`);
        out.push(`${IND}private static final Set<String> PERSIST = Set.of(${this.persist().map(lit).join(', ')});`);
      }
    }
    out.push('');
    out.push(`${IND}private ${this.cls}() {`);
    out.push(`${IND}}`);
    out.push('');
    for (const l of body) out.push(IND + l.replace(/\n/g, '\n' + IND));
    const extra = [command, triggers, ...[...this.forms.values()].map((f) => f.code)].filter(Boolean);
    for (const hl of [...extra, ...helpers]) {
      out.push('');
      for (const l of hl.split('\n')) out.push(l ? IND + l : '');
    }
    out.push('}');
    out.push('');
    return out.join('\n');
  }

  helperCode() {
    const h = [];
    if (this.helpers.has('vars') && this.persist().length) {
      this.imp('de.flyingfinger.glyphwork.api.View', 'de.flyingfinger.glyphwork.api.Click', 'org.bukkit.NamespacedKey',
        'org.bukkit.persistence.PersistentDataType');
      h.push(`/**
 * A menu variable for this viewer: set on this screen, else kept with the player (PERSIST,
 * YAML "persist:"), else its start value.
 */
private static String var(View v, String name) {
    String value = v.get("${this.id}:" + name, (String) null);
    if (value == null && PERSIST.contains(name)) {
        value = v.player().getPersistentDataContainer().get(dataKey(name), PersistentDataType.STRING);
    }
    return value != null ? value : DEFAULTS.getOrDefault(name, "");
}

/** Sets a variable (null: back to its start value); PERSIST ones are kept with the player. */
private static void set(Click c, String name, String value) {
    c.set("${this.id}:" + name, value);
    if (PERSIST.contains(name)) {
        if (value == null) {
            c.player().getPersistentDataContainer().remove(dataKey(name));
        } else {
            c.player().getPersistentDataContainer().set(dataKey(name), PersistentDataType.STRING, value);
        }
    }
}

/** Where a kept variable is stored in the player's data (change "myplugin" to your plugin's name). */
private static NamespacedKey dataKey(String name) {
    return new NamespacedKey("myplugin", ${lit(this.id.replace(/[^a-z0-9._-]/g, '_') + '/')} + name);
}`);
    } else if (this.helpers.has('vars')) {
      this.imp('de.flyingfinger.glyphwork.api.View', 'de.flyingfinger.glyphwork.api.Click');
      h.push(`/** A menu variable for this viewer (kept per player while the screen is open). */
private static String var(View v, String name) {
    return v.get("${this.id}:" + name, DEFAULTS.getOrDefault(name, ""));
}`);
      h.push(`private static void set(Click c, String name, String value) {
    c.set("${this.id}:" + name, value);
}`);
    }
    if (this.helpers.has('holds')) {
      this.helpers.add('number');
      h.push(`/** A condition like in YAML: numbers compared as numbers, texts ignoring case. */
private static boolean holds(String left, String op, String right) {
    String l = left.trim();
    String r = right.trim();
    Double a = parse(l);
    Double b = parse(r);
    boolean nums = a != null && b != null;
    return switch (op) {
        case "==" -> nums ? a.equals(b) : l.equalsIgnoreCase(r);
        case "!=" -> nums ? !a.equals(b) : !l.equalsIgnoreCase(r);
        case ">" -> nums && a > b;
        case ">=" -> nums && a >= b;
        case "<" -> nums && a < b;
        case "<=" -> nums && a <= b;
        case "contains" -> l.toLowerCase().contains(r.toLowerCase());
        case "!contains" -> !l.toLowerCase().contains(r.toLowerCase());
        default -> false;
    };
}`);
    }
    if (this.helpers.has('number') || this.helpers.has('format')) {
      this.helpers.add('number');
      h.push(`/** A number from a text ("12", "1,234.5"), 0 if it is none. */
private static double number(String s) {
    Double d = parse(s.trim());
    return d == null ? 0 : d;
}

private static Double parse(String s) {
    try {
        return Double.parseDouble(s.matches("-?[0-9]{1,3}(,[0-9]{3})+(\\\\.[0-9]+)?") ? s.replace(",", "") : s);
    } catch (NumberFormatException e) {
        return null;
    }
}`);
    }
    if (this.helpers.has('format')) {
      h.push(`/** 2.0 -> "2", 2.5 -> "2.5". */
private static String format(double d) {
    return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d);
}`);
    }
    if (this.helpers.has('openMenu')) {
      this.imp('de.flyingfinger.glyphwork.api.Glyphwork', 'de.flyingfinger.glyphwork.api.Click');
      h.push(`/** Opens a YAML menu of plugins/Glyphwork/menus/ (like "open:"); nothing if there is no such menu. */
private static void openMenu(Click c, String id) {
    Scene next = Glyphwork.get().menu(id);
    if (next != null) {
        c.open(next);
    }
}`);
    }
    if (this.helpers.has('cooldown')) {
      this.imp('de.flyingfinger.glyphwork.api.Glyphwork', 'de.flyingfinger.glyphwork.api.View', 'java.time.Duration');
      h.push(`/**
 * Milliseconds left of a cooldown (shared with the YAML menu: same key); while it runs, the screen
 * is drawn again when the shown time changes.
 */
private static long cooldown(View v, String key, long millis) {
    long left = Glyphwork.get().cooldownLeft(v.player(), key, Duration.ofMillis(millis)).toMillis();
    if (left > 0) {
        long next = left <= 60_000 ? (left - 1) % 1000 + 1 : (left - 1) % 60_000 + 1;
        v.redrawAfter(Duration.ofMillis(next + 50));
    }
    return left;
}

/** 7 s, 12 min, 3 h 12 min, 1 d 4 h */
private static String duration(long ms) {
    long s = (ms + 999) / 1000;
    if (s < 60) {
        return s + " s";
    }
    long min = (s + 59) / 60;
    if (min < 60) {
        return min + " min";
    }
    long h = min / 60;
    if (h < 24) {
        return h + " h" + (min % 60 > 0 ? " " + min % 60 + " min" : "");
    }
    return h / 24 + " d" + (h % 24 > 0 ? " " + h % 24 + " h" : "");
}`);
    }
    if (this.helpers.has('limit')) {
      h.push(`private static String limit(String s, int max) {
    return s.length() > max ? s.substring(0, max) : s;
}`);
    }
    if (this.helpers.has('placeholder')) {
      h.push(`/** Other placeholders: hook PlaceholderAPI in here (PlaceholderAPI.setPlaceholders(v.player(), text)). */
private static String placeholder(View v, String placeholder) {
    return placeholder;
}`);
      this.imp('de.flyingfinger.glyphwork.api.View');
    }
    if (this.helpers.has('entry')) {
      this.imp('net.kyori.adventure.text.Component', 'net.kyori.adventure.text.format.TextColor', 'java.util.function.Consumer',
        'de.flyingfinger.glyphwork.api.Click', 'org.jspecify.annotations.Nullable');
      h.push(`/** One entry of a list, grid or table. */
private record Entry(String text, @Nullable String icon, @Nullable String count, TextColor color, @Nullable TextColor tint,
                     @Nullable Component tooltip, boolean selected, List<String> cells, Consumer<Click> onClick) {
    String cell(int i) {
        return i < cells.size() ? cells.get(i) : "";
    }
}`);
    }
    return h;
  }
}

function indent(s, n) {
  const p = IND.repeat(n);
  return p + s.replace(/\n/g, '\n' + p);
}

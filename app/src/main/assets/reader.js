(function () {
  if (window.__pw) return;
  window.__pw = true;
  var B = window.PWB;
  var cfg = null, page = 0, pages = 1, anchorFrac = 0;
  var head = document.head || document.documentElement;

  var vp = document.createElement('meta');
  vp.name = 'viewport';
  vp.content = 'width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no';
  head.appendChild(vp);
  var style = document.createElement('style');
  style.id = 'pw-style';
  head.appendChild(style);
  var hl = document.createElement('div');
  hl.id = 'pw-hl';
  hl.style.cssText = 'position:fixed;left:0;top:0;width:0;height:0;pointer-events:none;z-index:2147483647';
  document.documentElement.appendChild(hl);

  function W() { return window.innerWidth; }
  function H() { return window.innerHeight; }

  function buildCss(c) {
    var m = c.margin, mv = c.marginV, s = '';
    s += 'html{background-color:' + c.bg + ' !important;' +
      (c.texture ? 'background-image:' + c.texture + ' !important;background-attachment:fixed !important;' + (c.texCover ? 'background-size:cover !important;' : '') : '') +
      '-webkit-text-size-adjust:100%;}';
    s += 'body{background:transparent !important;color:' + c.fg + ' !important;font-family:' + c.font + ' !important;' +
      'font-size:' + c.size + '% !important;line-height:' + c.lh + ' !important;margin:0 !important;' +
      '-webkit-touch-callout:none;-webkit-user-select:none;user-select:none;-webkit-tap-highlight-color:transparent;' +
      'box-sizing:border-box !important;word-wrap:break-word;overflow-wrap:break-word;}';
    s += 'body *{color:inherit !important;background-color:transparent !important;line-height:inherit !important;-webkit-user-select:none;user-select:none}';
    s += 'body :not(pre):not(code):not(kbd):not(samp){font-family:inherit !important}';
    s += 'a,a *{color:' + c.link + ' !important}';
    s += 'img,svg,video{max-width:100% !important;max-height:calc(100vh - ' + (mv * 2) + 'px) !important;object-fit:contain;break-inside:avoid;}';
    s += 'img{height:auto}';
    s += 'h1,h2,h3,h4,h5,h6{break-after:avoid;-webkit-column-break-after:avoid}';
    s += 'p{orphans:2;widows:2}';
    if (c.paged) {
      s += 'html{overflow:hidden !important;height:100% !important}';
      s += 'body{padding:' + mv + 'px ' + m + 'px !important;height:100vh !important;width:100vw !important;' +
        'column-width:calc(100vw - ' + (m * 2) + 'px) !important;column-gap:' + (m * 2) + 'px !important;column-fill:auto !important;}';
    } else {
      s += 'html{overflow-y:auto !important;overflow-x:hidden !important}';
      s += 'body{padding:' + mv + 'px ' + m + 'px !important;width:100% !important}';
    }
    return s;
  }

  function relayout() {
    if (!cfg) return;
    if (cfg.paged) {
      var sw = document.documentElement.scrollWidth;
      pages = Math.max(1, Math.round(sw / W()));
      go(Math.floor(anchorFrac * pages + 0.0001), true);
    } else {
      pages = 1;
    }
  }

  function report() {
    if (cfg && cfg.paged) B.onPos(page, pages);
    else {
      var max = Math.max(1, document.documentElement.scrollHeight - H());
      B.onPos(Math.round(Math.min(1, window.pageYOffset / max) * 1000), 1000);
    }
  }

  function go(p, quiet) {
    if (!cfg) return;
    if (cfg.paged) {
      page = Math.max(0, Math.min(pages - 1, p));
      window.scrollTo(page * W(), 0);
      anchorFrac = page / pages;
    }
    if (!quiet) { clearHl(); }
    report();
  }

  function next() {
    if (!cfg) return;
    if (cfg.paged) { if (page < pages - 1) go(page + 1); else B.onEdge(1); }
    else {
      var atEnd = window.pageYOffset + H() >= document.documentElement.scrollHeight - 4;
      if (atEnd) B.onEdge(1); else { window.scrollBy(0, H() * 0.9); clearHl(); }
    }
  }
  function prev() {
    if (!cfg) return;
    if (cfg.paged) { if (page > 0) go(page - 1); else B.onEdge(-1); }
    else {
      if (window.pageYOffset <= 2) B.onEdge(-1); else { window.scrollBy(0, -H() * 0.9); clearHl(); }
    }
  }
  window.pwNext = next;
  window.pwPrev = prev;

  function anchor(id) {
    var el = document.getElementById(id) || document.getElementsByName(id)[0];
    if (!el) return false;
    if (cfg.paged) {
      var r = el.getBoundingClientRect();
      go(Math.floor((r.left + window.pageXOffset) / W() + 0.0001));
    } else {
      el.scrollIntoView();
      report();
    }
    return true;
  }

  window.pwApply = function (c) {
    var keep = cfg ? (cfg.paged ? anchorFrac : null) : null;
    cfg = c;
    style.textContent = buildCss(c);
    if (keep !== null && c.paged) anchorFrac = keep;
    relayout();
    setTimeout(relayout, 120);
    setTimeout(relayout, 500);
  };

  // frac: 0..1 position inside this chapter; anchorId: optional fragment
  window.pwStart = function (frac, anchorId) {
    anchorFrac = frac >= 1 ? 0.9999 : frac;
    relayout();
    if (anchorId) { setTimeout(function () { anchor(anchorId); }, 30); }
    if (!cfg.paged && !anchorId && frac > 0) {
      var max = Math.max(1, document.documentElement.scrollHeight - H());
      window.scrollTo(0, frac >= 1 ? max : max * frac);
    }
    report();
    B.onReady(pages);
    var imgs = document.images;
    for (var i = 0; i < imgs.length; i++) { if (!imgs[i].complete) imgs[i].addEventListener('load', relayout); }
    if (document.fonts && document.fonts.ready) document.fonts.ready.then(relayout);
  };
  window.pwGoAnchor = anchor;
  window.pwFrac = function () { return anchorFrac; };

  window.addEventListener('scroll', function () {
    if (cfg && !cfg.paged) { clearTimeout(window.__pwst); window.__pwst = setTimeout(report, 120); }
  }, { passive: true });
  window.addEventListener('resize', function () { setTimeout(relayout, 50); });

  // ---------------- highlight ----------------
  function clearHl() { hl.innerHTML = ''; }
  window.pwClear = clearHl;
  function drawRects(range, color) {
    var rs = range.getClientRects();
    for (var i = 0; i < rs.length; i++) {
      var r = rs[i];
      if (r.width < 1 || r.right <= 0 || r.left >= W()) continue;
      var d = document.createElement('div');
      d.style.cssText = 'position:fixed;border-radius:3px;left:' + r.left + 'px;top:' + r.top + 'px;width:' + r.width + 'px;height:' + r.height + 'px;background:' + color;
      hl.appendChild(d);
    }
  }
  function union(range) {
    var rs = range.getClientRects(), l = 1e9, t = 1e9, r = -1e9, b = -1e9, any = false;
    for (var i = 0; i < rs.length; i++) {
      var q = rs[i];
      if (q.width < 1 || q.right <= 0 || q.left >= W()) continue;
      any = true;
      l = Math.min(l, q.left); t = Math.min(t, q.top); r = Math.max(r, q.right); b = Math.max(b, q.bottom);
    }
    return any ? [l, t, r, b] : null;
  }

  // ---------------- word + sentence under finger ----------------
  var WORD = /[\p{L}\p{M}\p{N}'\u2019\-]/u;
  var TERM = '.!?\u2026\u3002\uff01\uff1f';
  var CLOSERS = /[\s"'\u201d\u2019\u00bb)\]]/;

  function caretAt(x, y) {
    if (document.caretRangeFromPoint) return document.caretRangeFromPoint(x, y);
    if (document.caretPositionFromPoint) {
      var p = document.caretPositionFromPoint(x, y);
      if (!p) return null;
      var r = document.createRange(); r.setStart(p.offsetNode, p.offset); r.collapse(true); return r;
    }
    return null;
  }

  function blockOf(node) {
    var n = node.nodeType === 3 ? node.parentNode : node;
    while (n && n !== document.body) {
      var d = window.getComputedStyle(n).display;
      if (d.indexOf('inline') !== 0 && d !== 'contents') return n;
      n = n.parentNode;
    }
    return document.body;
  }

  function textNodes(block) {
    var w = document.createTreeWalker(block, NodeFilter.SHOW_TEXT, null), list = [], pos = 0, s = '', n;
    while ((n = w.nextNode())) {
      var tag = n.parentNode && n.parentNode.nodeName.toLowerCase();
      if (tag === 'script' || tag === 'style') continue;
      list.push({ n: n, start: pos, end: pos + n.data.length });
      s += n.data; pos += n.data.length;
    }
    return { list: list, s: s };
  }

  function locate(list, off, preferEnd) {
    for (var i = 0; i < list.length; i++) {
      var e = list[i];
      if (preferEnd ? (off > e.start && off <= e.end) : (off >= e.start && off < e.end)) return { n: e.n, o: off - e.start };
    }
    var last = list[list.length - 1];
    return { n: last.n, o: last.n.data.length };
  }

  function longPress(x, y) {
    var r = caretAt(x, y);
    if (!r || r.startContainer.nodeType !== 3) return;
    var node = r.startContainer, text = node.data, i = r.startOffset;
    if (i >= text.length || !WORD.test(text.charAt(i))) { if (i > 0 && WORD.test(text.charAt(i - 1))) i--; else return; }
    var a = i, b = i + 1;
    while (a > 0 && WORD.test(text.charAt(a - 1))) a--;
    while (b < text.length && WORD.test(text.charAt(b))) b++;
    while (a < b && /['\u2019\-]/.test(text.charAt(a))) a++;
    while (b > a && /['\u2019\-]/.test(text.charAt(b - 1))) b--;
    if (b <= a) return;
    var word = text.substring(a, b);
    var wr = document.createRange(); wr.setStart(node, a); wr.setEnd(node, b);
    var wu = union(wr);
    if (!wu) return;
    if (x < wu[0] - 14 || x > wu[2] + 14 || y < wu[1] - 14 || y > wu[3] + 14) return;

    var block = blockOf(node), tn = textNodes(block), s = tn.s, gOff = 0;
    for (var k = 0; k < tn.list.length; k++) if (tn.list[k].n === node) { gOff = tn.list[k].start; break; }
    var ws = gOff + a, we = gOff + b, sa = 0, sb = s.length, j;
    for (j = ws - 1; j >= 0; j--) {
      if (TERM.indexOf(s.charAt(j)) >= 0 && (j + 1 >= s.length || CLOSERS.test(s.charAt(j + 1)))) { sa = j + 1; break; }
    }
    while (sa < ws && CLOSERS.test(s.charAt(sa))) sa++;
    for (j = we; j < s.length; j++) {
      if (TERM.indexOf(s.charAt(j)) >= 0 && (j + 1 >= s.length || CLOSERS.test(s.charAt(j + 1)))) {
        sb = j + 1;
        while (sb < s.length && /["'\u201d\u2019\u00bb)\]]/.test(s.charAt(sb))) sb++;
        break;
      }
    }
    var p1 = locate(tn.list, sa, false), p2 = locate(tn.list, sb, true);
    var sr = document.createRange(); sr.setStart(p1.n, p1.o); sr.setEnd(p2.n, p2.o);
    var su = union(sr) || wu;
    clearHl();
    drawRects(sr, 'rgba(255,205,64,0.20)');
    drawRects(wr, 'rgba(255,170,0,0.45)');
    var sentence = s.substring(sa, sb).replace(/\s+/g, ' ').trim();
    B.onLookup(word, sentence, su[0], su[1], su[2], su[3], wu[0], wu[1], wu[2], wu[3]);
  }

  // ---------------- touch / tap ----------------
  var tx = 0, ty = 0, moved = false, lpTimer = null, lpFired = false, multi = false;
  document.addEventListener('contextmenu', function (e) { e.preventDefault(); });
  document.addEventListener('touchstart', function (e) {
    if (e.touches.length > 1) { multi = true; clearTimeout(lpTimer); return; }
    multi = false;
    var t = e.touches[0];
    tx = t.clientX; ty = t.clientY; moved = false; lpFired = false;
    clearTimeout(lpTimer);
    lpTimer = setTimeout(function () { if (!moved && !multi) { lpFired = true; longPress(tx, ty); } }, 420);
  }, { passive: true });
  document.addEventListener('touchmove', function (e) {
    var t = e.touches[0];
    if (Math.abs(t.clientX - tx) > 12 || Math.abs(t.clientY - ty) > 12) { moved = true; clearTimeout(lpTimer); }
  }, { passive: true });
  document.addEventListener('touchend', function (e) {
    clearTimeout(lpTimer);
    if (lpFired) { e.preventDefault(); return; }
    if (!cfg || !cfg.paged || multi) return;
    var t = e.changedTouches[0], dx = t.clientX - tx, dy = t.clientY - ty;
    if (Math.abs(dx) > 55 && Math.abs(dx) > Math.abs(dy) * 1.5) {
      e.preventDefault();
      B.onSwipe(dx < 0 ? 1 : -1);
      if (dx < 0) next(); else prev();
    }
  }, { passive: false });
  document.addEventListener('click', function (e) {
    var a = e.target && e.target.closest ? e.target.closest('a') : null;
    if (a) {
      var h = a.getAttribute('href');
      if (h && h.charAt(0) === '#') { e.preventDefault(); anchor(decodeURIComponent(h.slice(1))); }
      return;
    }
    var f = e.clientX / W();
    if (cfg && cfg.tapZones) {
      if (f < 0.28) { B.onTap(-1); prev(); return; }
      if (f > 0.72) { B.onTap(1); next(); return; }
    }
    B.onTap(0);
  });
})();

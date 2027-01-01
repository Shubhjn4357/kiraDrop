/*
 * Self-contained offline ISO/IEC 18004 QR Code encoder (Byte mode, ECC Level M, Versions 1–10).
 * Zero external dependencies — renders crisp inline SVG with a 4-module quiet zone.
 */
(() => {
  const EXP = new Uint8Array(512);
  const LOG = new Uint8Array(256);
  (() => {
    let x = 1;
    for (let i = 0; i < 255; i++) {
      EXP[i] = x;
      LOG[x] = i;
      x <<= 1;
      if (x & 0x100) x ^= 0x11d;
    }
    for (let i = 255; i < 512; i++) EXP[i] = EXP[i - 255];
  })();

  const gfMul = (a, b) => (a === 0 || b === 0 ? 0 : EXP[LOG[a] + LOG[b]]);

  function rsGeneratorPoly(degree) {
    let poly = new Uint8Array([1]);
    for (let i = 0; i < degree; i++) {
      const next = new Uint8Array(poly.length + 1);
      const factor = EXP[i];
      for (let j = 0; j < poly.length; j++) {
        next[j] ^= poly[j];
        next[j + 1] ^= gfMul(poly[j], factor);
      }
      poly = next;
    }
    return poly;
  }

  function rsComputeEc(data, ecCount) {
    const gen = rsGeneratorPoly(ecCount);
    const rem = new Uint8Array(ecCount);
    for (let i = 0; i < data.length; i++) {
      const factor = data[i] ^ rem[0];
      rem.copyWithin(0, 1);
      rem[ecCount - 1] = 0;
      if (factor !== 0) {
        for (let j = 0; j < ecCount; j++) {
          rem[j] ^= gfMul(gen[j + 1], factor);
        }
      }
    }
    return rem;
  }

  // Version tables for ECC Level M: [totalData, ecPerBlock, blocksSpec([count, dataPerBlock]...)]
  const VERSION_SPECS = [
    null,
    { data: 16, ec: 10, blocks: [[1, 16]], align: [] },
    { data: 28, ec: 16, blocks: [[1, 28]], align: [6, 18] },
    { data: 44, ec: 26, blocks: [[1, 44]], align: [6, 22] },
    { data: 64, ec: 18, blocks: [[2, 32]], align: [6, 26] },
    { data: 86, ec: 24, blocks: [[2, 43]], align: [6, 30] },
    { data: 108, ec: 16, blocks: [[4, 27]], align: [6, 34] },
    { data: 124, ec: 18, blocks: [[4, 31]], align: [6, 22, 38] },
    { data: 154, ec: 22, blocks: [[2, 38], [2, 39]], align: [6, 24, 42] },
    { data: 182, ec: 22, blocks: [[3, 36], [2, 37]], align: [6, 26, 46] },
    { data: 216, ec: 26, blocks: [[4, 43], [1, 44]], align: [6, 28, 50] },
    { data: 254, ec: 30, blocks: [[1, 50], [4, 51]], align: [6, 30, 54] },
    { data: 290, ec: 22, blocks: [[6, 36], [2, 37]], align: [6, 32, 58] },
    { data: 334, ec: 22, blocks: [[8, 37], [1, 38]], align: [6, 34, 62] },
    { data: 365, ec: 24, blocks: [[4, 40], [5, 41]], align: [6, 26, 46, 66] },
  ];

  // Remainder bits per version (ISO/IEC 18004 Table 1)
  const REMAINDER_BITS = [0, 0, 7, 7, 7, 7, 7, 0, 0, 0, 0, 0, 0, 0, 3];

  function pickVersion(byteLen) {
    for (let v = 1; v < VERSION_SPECS.length; v++) {
      const lenBits = v <= 9 ? 8 : 16;
      const capBits = VERSION_SPECS[v].data * 8;
      const needed = 4 + lenBits + byteLen * 8;
      if (needed <= capBits) return v;
    }
    return -1;
  }

  function encodeDataBytes(bytes, version) {
    const spec = VERSION_SPECS[version];
    const bits = [];
    const pushBits = (val, count) => {
      for (let i = count - 1; i >= 0; i--) bits.push((val >>> i) & 1);
    };
    pushBits(0b0100, 4); // Byte mode
    pushBits(bytes.length, version <= 9 ? 8 : 16);
    for (let i = 0; i < bytes.length; i++) pushBits(bytes[i], 8);

    const maxBits = spec.data * 8;
    const term = Math.min(4, maxBits - bits.length);
    pushBits(0, term);
    while (bits.length % 8 !== 0) bits.push(0);

    const out = new Uint8Array(spec.data);
    let idx = 0;
    for (let i = 0; i < bits.length; i += 8) {
      let b = 0;
      for (let j = 0; j < 8; j++) b = (b << 1) | bits[i + j];
      out[idx++] = b;
    }
    const pads = [0xec, 0x11];
    let p = 0;
    while (idx < out.length) out[idx++] = pads[p++ & 1];
    return out;
  }

  function interleaveCodewords(dataBytes, version) {
    const spec = VERSION_SPECS[version];
    const dataBlocks = [];
    const ecBlocks = [];
    let offset = 0;
    for (const [count, size] of spec.blocks) {
      for (let i = 0; i < count; i++) {
        const block = dataBytes.subarray(offset, offset + size);
        offset += size;
        dataBlocks.push(block);
        ecBlocks.push(rsComputeEc(block, spec.ec));
      }
    }
    const maxDataLen = Math.max(...dataBlocks.map((b) => b.length));
    const result = [];
    for (let i = 0; i < maxDataLen; i++) {
      for (const b of dataBlocks) if (i < b.length) result.push(b[i]);
    }
    for (let i = 0; i < spec.ec; i++) {
      for (const b of ecBlocks) result.push(b[i]);
    }
    return result;
  }

  function bchFormatBits(ecBits, mask) {
    const data = (ecBits << 3) | mask;
    let d = data << 10;
    const poly = 0x537;
    while ((d >>> 10) !== 0) {
      let msb = 31 - Math.clz32(d);
      d ^= poly << (msb - 10);
    }
    return ((data << 10) | d) ^ 0x5412;
  }

  function bchVersionBits(version) {
    let d = version << 12;
    const poly = 0x1f25;
    while ((d >>> 12) !== 0) {
      let msb = 31 - Math.clz32(d);
      d ^= poly << (msb - 12);
    }
    return (version << 12) | d;
  }

  function createBaseMatrix(version) {
    const size = version * 4 + 17;
    const mod = Array.from({ length: size }, () => new Uint8Array(size));
    const reserved = Array.from({ length: size }, () => new Uint8Array(size));

    const setMod = (r, c, dark) => {
      if (r < 0 || c < 0 || r >= size || c >= size) return;
      mod[r][c] = dark ? 1 : 0;
      reserved[r][c] = 1;
    };

    const drawFinder = (r0, c0) => {
      for (let dr = -1; dr <= 7; dr++) {
        for (let dc = -1; dc <= 7; dc++) {
          const r = r0 + dr;
          const c = c0 + dc;
          if (r < 0 || c < 0 || r >= size || c >= size) continue;
          const inBox = dr >= 0 && dr <= 6 && dc >= 0 && dc <= 6;
          const dark =
            inBox &&
            (dr === 0 || dr === 6 || dc === 0 || dc === 6 || (dr >= 2 && dr <= 4 && dc >= 2 && dc <= 4));
          setMod(r, c, dark);
        }
      }
    };

    drawFinder(0, 0);
    drawFinder(0, size - 7);
    drawFinder(size - 7, 0);

    // Alignment patterns
    const centers = VERSION_SPECS[version].align;
    for (const r0 of centers) {
      for (const c0 of centers) {
        if (reserved[r0][c0]) continue;
        for (let dr = -2; dr <= 2; dr++) {
          for (let dc = -2; dc <= 2; dc++) {
            const dist = Math.max(Math.abs(dr), Math.abs(dc));
            setMod(r0 + dr, c0 + dc, dist !== 1);
          }
        }
      }
    }

    // Timing patterns
    for (let i = 8; i < size - 8; i++) {
      if (!reserved[6][i]) setMod(6, i, i % 2 === 0);
      if (!reserved[i][6]) setMod(i, 6, i % 2 === 0);
    }

    // Dark module + reserve format info areas
    setMod(4 * version + 9, 8, true);
    for (let i = 0; i < 9; i++) {
      if (!reserved[8][i]) reserved[8][i] = 1;
      if (!reserved[i][8]) reserved[i][8] = 1;
    }
    for (let i = 0; i < 8; i++) {
      if (!reserved[8][size - 1 - i]) reserved[8][size - 1 - i] = 1;
      if (!reserved[size - 1 - i][8]) reserved[size - 1 - i][8] = 1;
    }

    // Version info for v >= 7
    if (version >= 7) {
      const vBits = bchVersionBits(version);
      for (let i = 0; i < 18; i++) {
        const bit = ((vBits >>> i) & 1) === 1;
        const a = Math.floor(i / 3);
        const b = (i % 3) + size - 11;
        setMod(a, b, bit);
        setMod(b, a, bit);
      }
    }

    return { size, mod, reserved };
  }

  function applyFormatBits(mod, size, formatBits) {
    // Copy 1: top-left around finder pattern
    for (let i = 0; i <= 5; i++) mod[i][8] = (formatBits >>> i) & 1;
    mod[7][8] = (formatBits >>> 6) & 1;
    mod[8][8] = (formatBits >>> 7) & 1;
    mod[8][7] = (formatBits >>> 8) & 1;
    for (let i = 9; i < 15; i++) mod[8][14 - i] = (formatBits >>> i) & 1;

    // Copy 2: top-right and bottom-left around finders
    for (let i = 0; i < 8; i++) mod[8][size - 1 - i] = (formatBits >>> i) & 1;
    for (let i = 8; i < 15; i++) mod[size - 15 + i][8] = (formatBits >>> i) & 1;
  }

  function maskBit(mask, r, c) {
    switch (mask) {
      case 0: return (r + c) % 2 === 0;
      case 1: return r % 2 === 0;
      case 2: return c % 3 === 0;
      case 3: return (r + c) % 3 === 0;
      case 4: return (Math.floor(r / 2) + Math.floor(c / 3)) % 2 === 0;
      case 5: return ((r * c) % 2) + ((r * c) % 3) === 0;
      case 6: return (((r * c) % 2) + ((r * c) % 3)) % 2 === 0;
      default: return (((r + c) % 2) + ((r * c) % 3)) % 2 === 0;
    }
  }

  function penaltyScore(mod, size) {
    let score = 0;
    // Rule 1: runs of 5+
    for (let r = 0; r < size; r++) {
      let run = 1;
      for (let c = 1; c < size; c++) {
        if (mod[r][c] === mod[r][c - 1]) run++;
        else {
          if (run >= 5) score += 3 + (run - 5);
          run = 1;
        }
      }
      if (run >= 5) score += 3 + (run - 5);
    }
    for (let c = 0; c < size; c++) {
      let run = 1;
      for (let r = 1; r < size; r++) {
        if (mod[r][c] === mod[r - 1][c]) run++;
        else {
          if (run >= 5) score += 3 + (run - 5);
          run = 1;
        }
      }
      if (run >= 5) score += 3 + (run - 5);
    }
    // Rule 2: 2x2 blocks
    for (let r = 0; r < size - 1; r++) {
      for (let c = 0; c < size - 1; c++) {
        const v = mod[r][c];
        if (v === mod[r][c + 1] && v === mod[r + 1][c] && v === mod[r + 1][c + 1]) score += 3;
      }
    }
    // Rule 4: dark balance
    let dark = 0;
    for (let r = 0; r < size; r++) {
      for (let c = 0; c < size; c++) dark += mod[r][c];
    }
    const pct = (dark * 100) / (size * size);
    score += Math.floor(Math.abs(pct - 50) / 5) * 10;
    return score;
  }

  function generateMatrix(text) {
    const bytes = new TextEncoder().encode(String(text || ""));
    const version = pickVersion(bytes.length);
    if (version < 0) return null;

    const dataBytes = encodeDataBytes(bytes, version);
    const codewords = interleaveCodewords(dataBytes, version);
    const bitStream = [];
    for (const cw of codewords) {
      for (let i = 7; i >= 0; i--) bitStream.push((cw >>> i) & 1);
    }
    for (let i = 0; i < REMAINDER_BITS[version]; i++) bitStream.push(0);

    const { size, mod: baseMod, reserved } = createBaseMatrix(version);
    const dataMod = Array.from({ length: size }, () => new Uint8Array(size));

    let bitIdx = 0;
    let upward = true;
    for (let c = size - 1; c > 0; c -= 2) {
      if (c === 6) c--;
      for (let step = 0; step < size; step++) {
        const r = upward ? size - 1 - step : step;
        for (let dx = 0; dx < 2; dx++) {
          const cc = c - dx;
          if (reserved[r][cc]) continue;
          dataMod[r][cc] = bitIdx < bitStream.length ? bitStream[bitIdx++] : 0;
        }
      }
      upward = !upward;
    }

    let bestScore = Infinity;
    let bestMod = null;
    for (let mask = 0; mask < 8; mask++) {
      const candidate = baseMod.map((row) => row.slice());
      for (let r = 0; r < size; r++) {
        for (let c = 0; c < size; c++) {
          if (!reserved[r][c]) {
            candidate[r][c] = dataMod[r][c] ^ (maskBit(mask, r, c) ? 1 : 0);
          }
        }
      }
      applyFormatBits(candidate, size, bchFormatBits(0b00, mask)); // EC Level M = 00
      const sc = penaltyScore(candidate, size);
      if (sc < bestScore) {
        bestScore = sc;
        bestMod = candidate;
      }
    }
    return { size, modules: bestMod, version };
  }

  function renderSvg(text, options = {}) {
    let payload = String(text || "").trim();
    if (!payload) return null;
    let qr = generateMatrix(payload);
    // Graceful trim fallback if a very long URL exceeds max version capacity
    if (!qr && payload.length > 360) {
      const qIdx = payload.indexOf("?");
      qr = generateMatrix(qIdx > 0 ? payload.slice(0, qIdx) : payload.slice(0, 340));
    }
    if (!qr) return null;
    const quiet = options.quietZone ?? 4;
    const fg = options.fg || "#000000";
    const bg = options.bg || "#FFFFFF";
    const sizePx = options.size || 200;
    const total = qr.size + quiet * 2;
    let d = "";
    for (let r = 0; r < qr.size; r++) {
      for (let c = 0; c < qr.size; c++) {
        if (qr.modules[r][c]) {
          d += `M${c + quiet},${r + quiet}h1v1h-1z`;
        }
      }
    }
    const ns = "http://www.w3.org/2000/svg";
    const svg = document.createElementNS(ns, "svg");
    svg.setAttribute("xmlns", ns);
    svg.setAttribute("width", String(sizePx));
    svg.setAttribute("height", String(sizePx));
    svg.setAttribute("viewBox", `0 0 ${total} ${total}`);
    svg.setAttribute("role", "img");
    svg.setAttribute("aria-label", options.label || "QR code");
    svg.setAttribute("shape-rendering", "crispEdges");
    svg.style.display = "block";
    svg.style.width = "100%";
    svg.style.height = "100%";

    const rect = document.createElementNS(ns, "rect");
    rect.setAttribute("width", String(total));
    rect.setAttribute("height", String(total));
    rect.setAttribute("fill", bg);
    svg.appendChild(rect);

    const path = document.createElementNS(ns, "path");
    path.setAttribute("d", d);
    path.setAttribute("fill", fg);
    svg.appendChild(path);
    return svg;
  }

  window.KiraQR = { generateMatrix, renderSvg };
})();

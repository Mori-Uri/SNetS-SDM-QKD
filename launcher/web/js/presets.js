/*
 * Predefined topologies and multi-core fibre layouts.
 *
 * - TOPOLOGIES: node coordinates (screen units, y downwards) and undirected links
 *   with their length in km. Applying one writes both directions of every link
 *   (same slots and slot width on all links) and stores the coordinates as
 *   "x"/"y" fields of each node; the simulator ignores these extra fields.
 * - CORES: positions (fibre radius ~ 1) and adjacency of the MCF layouts, by key: '2', '3tri', '3lin', '5', '7',
 *   '12', '19' (1.18.0: the 3- and 5-core layouts reuse the positions of the 7-core fibre). The same positions are used in the Rede preview and in the
 *   per-core diagram of the results.
 * - coordsFor(network): node coordinates of any network (x/y fields, a known
 *   topology with the same links, or an automatic force layout).
 */
(function (App) {
  'use strict';

  // 1.18.0: group ('backbone' or 'metro') and, optionally, the relay (trusted) nodes drawn inside each link
  const T = (id, name, desc, xy, links, group, relays) => ({
    id, name, desc, group: group || 'backbone',
    nodes: Object.entries(xy).map(([n, p]) => ({ id: n, x: p[0], y: p[1] })),
    links: links.trim().split(/\s+/).map((s) => {
      const m = /^(\d+)-(\d+):(\d+(?:\.\d+)?)$/.exec(s);
      return [m[1], m[2], Number(m[3])];
    }),
    relays: relays ? Object.fromEntries(relays.trim().split(/\s+/).map((s) => { const m = /^(\d+)-(\d+):(\d+)$/.exec(s); return [m[1] + '-' + m[2], Number(m[3])]; })) : null,
  });
  const TOPOLOGY_GROUPS = [['metro', 'Metropolitanas e de pequena escala'], ['backbone', 'Backbone (longa distância)']];
  /** 1.18.0: relay nodes of a link of a preset (either spelling of the link), or 0. */
  function relaysOf(t, a, b) { return t && t.relays ? (t.relays[a + '-' + b] || t.relays[b + '-' + a] || 0) : 0; }

  const TOPOLOGIES = [
    T('nsfnet', 'NSFNet (14 nós, 21 enlaces)', 'Rede acadêmica dos EUA', {
      1: [160, 137], 2: [28, 265], 3: [158, 398], 4: [258, 325], 5: [402, 390], 6: [530, 530], 7: [535, 280],
      8: [617, 200], 9: [746, 200], 10: [705, 512], 11: [712, 66], 12: [887, 117], 13: [952, 257], 14: [853, 340],
    }, `1-2:1050 1-3:1500 1-8:1800 2-3:600 2-4:600 3-6:1500 4-5:600 4-11:1500 5-6:1300 5-7:600 6-10:1050
        6-14:1500 7-8:750 7-10:1350 8-9:750 9-10:800 9-12:300 9-13:300 11-12:500 11-13:750 12-14:800 13-14:300`),
    T('usa', 'USA (24 nós, 43 enlaces)', 'Backbone continental dos EUA', {
      1: [128, 52], 2: [86, 152], 3: [228, 146], 4: [66, 272], 5: [208, 275], 6: [104, 328], 7: [88, 406], 8: [245, 433],
      9: [342, 268], 10: [363, 403], 11: [490, 140], 12: [499, 258], 13: [500, 378], 14: [472, 460], 15: [855, 45],
      16: [661, 162], 17: [824, 170], 18: [641, 257], 19: [787, 245], 20: [746, 306], 21: [643, 383], 22: [793, 383],
      23: [633, 481], 24: [740, 481],
    }, `1-2:400 1-3:500 2-3:475 2-4:550 3-5:500 3-9:600 3-11:950 4-5:500 4-6:125 4-7:500 5-6:425 5-8:550 5-9:500
        6-7:400 7-8:600 8-10:450 9-10:500 9-11:700 9-12:500 10-13:475 10-14:400 11-12:450 11-15:1300 11-16:650
        12-13:450 12-18:500 13-14:325 13-21:550 14-23:600 15-17:600 16-17:650 16-18:300 17-19:350 18-19:500
        18-20:400 18-21:500 19-20:150 20-21:425 20-22:300 21-22:500 21-23:400 22-24:450 23-24:450`),
    T('cost239', 'COST239 (11 nós, 26 enlaces)', 'Rede pan-europeia', {
      1: [337, 62], 2: [102, 165], 3: [220, 227], 4: [395, 188], 5: [158, 334], 6: [313, 338], 7: [520, 268],
      8: [88, 437], 9: [453, 380], 10: [677, 226], 11: [500, 465],
    }, `1-2:1510 1-3:960 1-4:590 1-7:940 2-3:750 2-5:590 2-8:650 3-4:860 3-5:510 3-6:590 4-7:540 4-8:1290
        4-10:860 5-6:520 5-8:500 5-11:1130 6-7:930 6-8:600 6-9:550 7-9:765 7-10:520 8-9:800 8-11:1020 9-10:930
        9-11:520 10-11:1020`),
    T('net28', 'EON (28 nós, 44 enlaces)', 'Rede óptica elástica europeia de 28 nós', {
      1: [158, 115], 2: [57, 212], 3: [182, 302], 4: [287, 272], 5: [420, 40], 6: [512, 85], 7: [437, 184],
      8: [365, 276], 9: [446, 292], 10: [618, 290], 11: [216, 382], 12: [276, 343], 13: [373, 356], 14: [326, 416],
      15: [412, 418], 16: [531, 389], 17: [141, 512], 18: [270, 522], 19: [333, 481], 20: [400, 511], 21: [497, 447],
      22: [586, 447], 23: [30, 662], 24: [194, 628], 25: [459, 650], 26: [522, 523], 27: [623, 540], 28: [716, 766],
    }, `1-2:500 1-4:1300 2-3:700 3-4:700 3-12:700 3-11:500 4-8:700 4-12:200 5-6:700 5-7:700 6-10:1500 7-9:700
        8-9:500 8-13:700 9-10:1000 9-13:700 9-15:1000 9-16:500 10-22:1000 11-12:500 11-14:700 11-17:1000
        11-18:700 12-13:500 13-14:200 13-15:500 14-15:500 14-19:200 15-20:500 15-21:700 16-21:500 16-22:700
        17-23:1000 18-19:500 18-24:1000 19-20:500 20-25:700 21-26:500 22-27:500 23-24:1000 25-26:1000 25-28:1800
        26-27:700 27-28:1500`),
    T('net12', 'JPN (12 nós, 17 enlaces)', 'Rede japonesa de 12 nós', {
      1: [482, 20], 2: [477, 115], 3: [440, 213], 4: [390, 170], 5: [306, 144], 6: [204, 108], 7: [294, 224],
      8: [173, 176], 9: [113, 173], 10: [138, 232], 11: [51, 218], 12: [35, 342],
    }, `1-2:594 1-4:1257 2-3:352 3-4:48 3-7:366 4-5:251 5-6:251 5-7:251 6-8:253 7-8:187 7-10:491 8-9:342
        9-10:67 9-11:281 10-11:365 10-12:1159 11-12:912`),
    T('core5', 'Núcleo pequeno (5 nós, 6 enlaces)', 'Rede de 5 nós da qualificação', {
      1: [180, 58], 2: [370, 58], 3: [180, 480], 4: [352, 508], 5: [270, 270],
    }, '1-2:76 1-3:86 2-5:90 5-3:80 2-4:100 3-4:70', 'metro'),
    T('butterfly', 'Borboleta (6 nós, 8 enlaces)', 'Topologia em borboleta', {
      1: [520, 62], 2: [440, 186], 3: [597, 186], 4: [440, 380], 5: [597, 380], 6: [520, 512],
    }, '1-2:30 1-3:40 2-3:50 2-4:55 3-5:55 4-5:50 4-6:40 5-6:30', 'metro'),
    T('metro', 'Metropolitana (8 nós, 11 enlaces)', 'Rede metropolitana', {
      1: [777, 68], 2: [670, 215], 3: [898, 215], 4: [670, 370], 5: [777, 370], 6: [898, 370], 7: [717, 515], 8: [843, 515],
    }, '1-2:30 1-3:25 2-3:40 2-4:50 3-6:20 4-7:40 5-6:40 5-7:45 5-8:30 6-8:35 7-8:20', 'metro'),
    // 1.18.0: small-scale topologies (Fig. 6 of the reference: (a) core, (b) metro, (c) DT with relay nodes)
    T('losango', 'Losango (5 nós, 6 enlaces)', 'Rede de 5 nós em losango (Fig. 6a); mesmo grafo do "Núcleo pequeno", com outra numeração', {
      1: [285, 525], 2: [450, 354], 3: [615, 525], 4: [450, 684], 5: [450, 519],
    }, '1-2:100 2-3:76 2-5:90 5-4:80 1-4:86 3-4:70', 'metro'),
    T('metro2', 'Metropolitana 2 (8 nós, 11 enlaces)', 'Rede metropolitana deitada (Fig. 6b); mesmo grafo da Metropolitana, com outra numeração', {
      1: [456, 870], 2: [579, 699], 3: [756, 699], 4: [948, 771], 5: [756, 891], 6: [948, 954], 7: [750, 1035], 8: [579, 1035],
    }, '1-2:25 2-3:20 3-4:35 3-5:40 5-4:30 4-6:20 5-6:45 6-7:40 7-8:50 2-8:40 1-8:30', 'metro'),
    // Parte 72: POTI (V1), mapa novo COM as derivações do cabo (J2 a J7 viram nós 25 a 30), km pelo traçado
    // (topologias_rascunho/poti_v2_enlaces.csv). Instituições com a mesma numeração da V2.
    T('poti_v1', 'POTI (V1) Teresina, com derivações (30 nós, 30 enlaces)', 'Rede metropolitana POTI (RNP, Teresina), versão V1: mapa com as derivações do cabo como nós (J2 a J7 = 25 a 30, pontos sem equipamento). Anel único com ramais. Nós: 1 PoP-PI, 2 FACIME, 3 CCS, 4 HGV, 5 CPTN, 6 HU, 7 EL-DIR, 8 EL-MAC, 9 SESAPI, 10 IFPI-S, 11 EL-CEN, 12 UAPI, 13 MDER, 14 IFPI-C, 15 CTU, 16 EMBRAPA, 17 NTI, 18 CCA, 19 EL-SAT, 20 IFPI-R, 21 UESPI-D, 22 IFPI-D, 23 EL-PPI, 24 SEDET, 25 J2, 26 J3, 27 J4, 28 J5, 29 J6, 30 J7', {
      1: [418, 575], 2: [350, 535], 3: [315, 492], 4: [291, 461], 5: [91, 375], 6: [494, 240], 7: [790, 691], 8:
      [424, 724], 9: [266, 733], 10: [236, 641], 11: [223, 610], 12: [247, 579], 13: [536, 562], 14: [242, 492], 15:
      [21, 362], 16: [367, 64], 17: [490, 169], 18: [620, 108], 19: [909, 340], 20: [902, 428], 21: [878, 608], 22:
      [979, 632], 23: [378, 858], 24: [216, 531], 25: [541, 185], 26: [259, 275], 27: [813, 440], 28: [825, 633],
      29: [484, 758], 30: [341, 759]
    }, `16-26:3.85 18-25:1.49 17-25:0.72 6-25:0.85 6-26:3.22 6-27:6.69 15-5:0.93 5-4:3.63 5-26:2.53 20-27:1.12
        4-3:0.47 4-14:0.69 3-2:0.68 2-1:1.05 13-1:1.47 12-11:0.51 12-24:0.69 12-1:2.46 21-28:0.89 22-28:2.13
        10-9:1.27 10-11:0.4 9-30:1.41 19-27:1.95 7-28:0.79 7-29:4.95 8-29:1.43 8-30:1.18 23-30:1.28 27-28:3.35`, 'metro'),
    // Parte 70: rede metropolitana POTI (Teresina), mapa novo, sem as derivações do cabo (J): os pontos que se encontravam numa
    // derivação ficam ligados direto, com os km dos trechos somados (topologias_rascunho/poti_v3_sem_derivacoes.csv)
    T('poti', 'POTI (V2) Teresina, sem derivações (24 nós, 37 enlaces)', 'Rede metropolitana POTI (RNP, Teresina), versão V2: sem as derivações do cabo. Nós: 1 PoP-PI, 2 FACIME, 3 CCS, 4 HGV, 5 CPTN, 6 HU, 7 EL-DIR, 8 EL-MAC, 9 SESAPI, 10 IFPI-S, 11 EL-CEN, 12 UAPI, 13 MDER, 14 IFPI-C, 15 CTU, 16 EMBRAPA, 17 NTI, 18 CCA, 19 EL-SAT, 20 IFPI-R, 21 UESPI-D, 22 IFPI-D, 23 EL-PPI, 24 SEDET', {
      1: [418, 575], 2: [350, 535], 3: [315, 492], 4: [291, 461], 5: [91, 375], 6: [494, 240], 7: [790, 691], 8:
      [424, 724], 9: [266, 733], 10: [236, 641], 11: [223, 610], 12: [247, 579], 13: [536, 562], 14: [242, 492], 15:
      [21, 362], 16: [367, 64], 17: [490, 169], 18: [620, 108], 19: [909, 340], 20: [902, 428], 21: [878, 608], 22:
      [979, 632], 23: [378, 858], 24: [216, 531]
    }, `6-18:2.34 17-18:2.21 2-3:0.68 3-4:0.47 5-15:0.93 5-16:6.38 4-5:3.63 5-6:5.75 10-11:0.4 11-12:0.51 7-8:6.38
        7-19:6.09 6-7:10.83 7-22:2.92 7-20:5.26 7-21:1.68 8-23:2.46 8-9:2.59 9-23:2.69 6-19:8.64 19-22:7.43 19-20:3.07
        19-21:6.19 6-16:7.07 1-2:1.05 4-14:0.69 6-22:12.17 6-20:7.81 6-17:1.57 6-21:10.93 20-22:6.6 21-22:3.02
        20-21:5.36 9-10:1.27 1-13:1.47 1-12:2.46 12-24:0.69`, 'metro'),
    // Parte 72: protótipo ILUSTRATIVO da REMESSA (RNP, Salvador). Pontos e ligações hipotéticos, km = linha reta x 1,3
    // (topologias_rascunho/remessa_prototipo.csv). Não é a topologia real: substituir quando houver o mapa da RNP/PoP-BA.
    T('remessa', 'REMESSA Salvador, protótipo (16 nós, 17 enlaces)', 'Protótipo ilustrativo da rede metropolitana REMESSA (RNP, Salvador): pontos e ligações hipotéticos, km em linha reta x 1,3. Anel de 12 enlaces, 4 ramais e 1 enlace de malha (8-15). Nós: 1 PoP-BA (UFBA Ondina), 2 UFBA Federação, 3 UFBA Canela/Reitoria, 4 HUPES, 5 Nazaré (Mat. Climério), 6 Pelourinho (FMB), 7 IFBA Barbalho, 8 Brotas, 9 Candeal (Fiocruz), 10 UNEB Cabula, 11 Narandiba, 12 CAB, 13 Pituaçu, 14 Piatã (CIMATEC), 15 Iguatemi, 16 Rio Vermelho', {
      1: [130, 484], 2: [168, 463], 3: [54, 424], 4: [30, 459], 5: [175, 321], 6: [134, 275], 7: [217, 229], 8: [279, 356],
      9: [341, 392], 10: [472, 101], 11: [576, 158], 12: [666, 136], 13: [797, 172], 14: [970, 30], 15: [493, 314], 16: [265, 548]
    }, `1-2:0.89 2-3:2.46 3-5:3.23 5-6:1.26 6-7:1.93 7-8:2.88 8-10:6.51 10-12:4.01 12-13:2.77 13-15:6.84 15-16:6.64
        16-1:3.04 3-4:0.87 8-9:1.46 10-11:2.41 13-14:4.55 8-15:4.46`, 'metro'),
    T('dt', 'DT (12 nós, 20 enlaces, 20 relays)', 'Rede Deutsche Telekom (Fig. 6c); os nós relay (13–32 na figura) viram nós confiáveis por enlace', {
      1: [1075, 195], 2: [532, 318], 3: [670, 338], 4: [825, 568], 5: [880, 125], 6: [862, 280], 7: [600, 420], 8: [1118, 370],
      9: [1162, 755], 10: [1080, 600], 11: [932, 742], 12: [1030, 805],
    }, `2-5:153 5-1:179 5-6:94 6-1:172 1-8:101 2-3:87 2-7:48 3-7:98 3-6:129 6-8:100 6-4:183 7-4:106 4-8:138 8-10:107
        4-10:87 4-11:121 11-10:110 10-9:106 11-12:102 12-9:170`, 'metro',
    `2-5:2 5-1:1 5-6:1 6-1:1 1-8:1 2-3:0 2-7:0 3-7:0 3-6:1 6-8:2 6-4:1 7-4:1 4-8:2 8-10:2 4-10:2 4-11:1 11-10:1 10-9:1
        11-12:0 12-9:0`),
    T('linha', 'Linha (2 nós, 1 enlace)', 'Um único enlace de 50 km entre dois nós (edite o comprimento na tabela de enlaces)', {
      1: [200, 300], 2: [700, 300],
    }, '1-2:50', 'metro'),
  ];

  // ------------------------------------------------------------ multi-core fibres

  function ringPos(order, radius, startDeg, clockwise) {
    const out = {};
    order.forEach((id, k) => {
      const th = (startDeg + (clockwise ? -1 : 1) * k * 360 / order.length) * Math.PI / 180;
      out[id] = { x: Math.cos(th) * radius, y: -Math.sin(th) * radius };
    });
    return out;
  }

  function coreSet(name, desc, pos, adj) {
    const ids = Object.keys(pos).map(Number).sort((a, b) => a - b);
    return { n: ids.length, name, desc, pos, adj, ids };
  }

  const CORES = {};
  CORES['2'] = coreSet('2 núcleos', 'Núcleo 0 à esquerda e 1 à direita, vizinhos entre si.',
    { 0: { x: -0.5, y: 0 }, 1: { x: 0.5, y: 0 } }, { 0: [1], 1: [0] });
  (function () {
    const pos = Object.assign({ 0: { x: 0, y: 0 } }, ringPos([1, 2, 3, 4, 5, 6], 1, 90, false));
    const adj = { 0: [1, 2, 3, 4, 5, 6] };
    for (let i = 1; i <= 6; i++) adj[i] = [0, i === 1 ? 6 : i - 1, i === 6 ? 1 : i + 1].sort((a, b) => a - b);
    CORES['7'] = coreSet('7 núcleos', 'Núcleo 0 no centro (vizinho de todos) e 1–6 em anel hexagonal.', pos, adj);
    // 1.18.0: 3 and 5 cores on positions of the 7-core fibre (core 0 = centre: medium fit in ABNE/ACINE)
    const P7 = pos;
    CORES['5'] = coreSet('5 núcleos', 'Núcleo 0 no centro (vizinho de todos) e 1–4 nos cantos de um quadrado (posições 2, 3, 5 e 6 da fibra de 7 núcleos); cada canto é vizinho dos dois cantos ao lado.',
      { 0: P7[0], 1: P7[2], 2: P7[3], 3: P7[5], 4: P7[6] },
      { 0: [1, 2, 3, 4], 1: [0, 2, 4], 2: [0, 1, 3], 3: [0, 2, 4], 4: [0, 1, 3] });
    CORES['3tri'] = coreSet('3 núcleos em triângulo', 'Núcleo 0 no centro e 1, 2 em cima (posições 2 e 6 da fibra de 7 núcleos); os três são vizinhos entre si.',
      { 0: P7[0], 1: P7[2], 2: P7[6] }, { 0: [1, 2], 1: [0, 2], 2: [0, 1] });
    CORES['3lin'] = coreSet('3 núcleos em linha', 'Núcleo 0 no centro, 1 à esquerda e 2 à direita; o 0 é vizinho dos dois e 1 e 2 não são vizinhos entre si.',
      { 0: { x: 0, y: 0 }, 1: { x: -1, y: 0 }, 2: { x: 1, y: 0 } }, { 0: [1, 2], 1: [0], 2: [0] });
  })();
  (function () {
    const order = [1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 0];
    const pos = ringPos(order, 1, 90, true);
    const adj = {};
    for (let i = 0; i < 12; i++) adj[i] = [(i + 11) % 12, (i + 1) % 12].sort((a, b) => a - b);
    CORES['12'] = coreSet('12 núcleos', 'Anel de 12 núcleos (1 no topo, sentido horário, 0 à esquerda do 1); cada núcleo tem 2 vizinhos.', pos, adj);
  })();
  (function () {
    const px = {
      0: [272, 72], 1: [362, 48], 2: [455, 72], 3: [200, 130], 4: [307, 150], 5: [412, 150], 6: [522, 135],
      7: [172, 238], 8: [267, 238], 9: [456, 238], 10: [552, 238], 11: [200, 338], 12: [307, 325], 13: [412, 325],
      14: [522, 338], 15: [272, 410], 16: [362, 440], 17: [455, 410], 18: [362, 240],
    };
    const pos = {};
    for (const [id, p] of Object.entries(px)) pos[id] = { x: (p[0] - 362) / 100, y: (p[1] - 240) / 100 };
    const adj = {
      0: [1, 3, 4], 1: [0, 2, 4, 5], 2: [1, 5, 6], 3: [0, 4, 7, 8], 4: [0, 1, 3, 5, 8, 18], 5: [1, 2, 4, 6, 9, 18],
      6: [2, 5, 9, 10], 7: [3, 8, 11], 8: [3, 4, 7, 11, 12, 18], 9: [5, 6, 10, 13, 14, 18], 10: [6, 9, 14],
      11: [7, 8, 12, 15], 12: [8, 11, 13, 15, 16, 18], 13: [9, 12, 14, 16, 17, 18], 14: [9, 10, 13, 17],
      15: [11, 12, 16], 16: [12, 13, 15, 17], 17: [13, 14, 16], 18: [4, 5, 8, 9, 12, 13],
    };
    CORES['19'] = coreSet('19 núcleos', 'Rede hexagonal: 18 no centro, anel interno 4, 5, 9, 13, 12, 8 e anel externo com 12 núcleos.', pos, adj);
  })();

  // 1.19.1 (Parte 44): fibras multibanda com o núcleo QKD virtual (banda do QCh ou fibra escura), sem vizinhos.
  CORES['mb1'] = Object.assign(coreSet('Monomodo + núcleo QKD virtual (multibanda)', 'Núcleo 0 = a fibra monomodo do tráfego clássico; núcleo 1 = núcleo QKD virtual (a banda do QCh em MB, ou a fibra escura em MF), sem vizinhos. Use núcleo QKD = 1 e, na Camada física QKD, multiband.hostCoreId = 0.',
    { 0: { x: 0, y: 0 }, 1: { x: 1.9, y: 0 } }, { 0: [], 1: [] }), { qkdCore: 1 });
  (function () {
    const c7 = CORES['7'];
    const pos = Object.assign({}, c7.pos, { 7: { x: 2.4, y: 0 } });
    const adj = Object.assign({}, c7.adj, { 7: [] });
    CORES['mb7'] = Object.assign(coreSet('7 núcleos + núcleo QKD virtual (multibanda)', 'Núcleos 0–6 = MCF de 7 núcleos para o tráfego clássico; núcleo 7 = núcleo QKD virtual (a banda do QCh de um núcleo em MB-SDM, ou a fibra escura em MF), sem vizinhos. Use núcleo QKD = 7 e escolha em multiband.hostCoreId o núcleo que carrega o QCh.',
      pos, adj), { qkdCore: 7 });
  })();

  /** Keys of the core presets in the order of the menu. */
  const CORE_KEYS = ['2', '3tri', '3lin', '5', '7', '12', '19', 'mb1', 'mb7'];

  /** network.cores array for a preset (key, or a number for the old 2/7/12/19 names). */
  function coresConfig(key) {
    const c = CORES[String(key)];
    return c.ids.map((id) => ({ id, adjacentCores: c.adj[id].slice() }));
  }

  /** Which preset key a network.cores array is (same ids and neighbours), or null. */
  function corePresetOf(cores) {
    if (!Array.isArray(cores)) return null;
    for (const key of CORE_KEYS) {
      const c = CORES[key];
      if (c.n !== cores.length) continue;
      let ok = true;
      for (const core of cores) {
        const want = c.adj[core.id];
        if (!want) { ok = false; break; }
        const got = [...new Set((core.adjacentCores || []).map(Number))].sort((a, b) => a - b);
        if (got.length !== want.length || got.some((v, i) => v !== want[i])) { ok = false; break; }
      }
      if (ok) return key;
    }
    return null;
  }

  /** Positions (radius ~1, y down) of the cores of a network.cores array. */
  function coreLayout(cores) {
    const pos = new Map();
    const preset = corePresetOf(cores);
    if (preset) {
      for (const core of cores) pos.set(core.id, Object.assign({}, CORES[preset].pos[core.id]));
      return pos;
    }
    const n = cores.length;
    const ids = cores.map((c) => c.id).sort((a, b) => a - b);
    const ring = (list, radius, startDeg) => Object.entries(ringPos(list, radius, startDeg, false)).forEach(([id, p]) => pos.set(Number(id), p));
    const center = n > 4 ? cores.find((c) => (c.adjacentCores || []).length === n - 1) : null;
    if (n === 2) { pos.set(ids[0], { x: -0.5, y: 0 }); pos.set(ids[1], { x: 0.5, y: 0 }); } else if (center) {
      pos.set(center.id, { x: 0, y: 0 });
      ring(ids.filter((i) => i !== center.id), 1, 90);
    } else ring(ids, 1, 90);
    return pos;
  }

  // ------------------------------------------------------------ topology helpers

  const pairKey = (a, b) => (String(a) < String(b) ? a + '|' + b : b + '|' + a);

  /** Undirected links of a network: [{a, b, km, dirs:Set('a>b')}] in file order. */
  function undirectedLinks(network) {
    const map = new Map();
    for (const l of (network && network.links) || []) {
      const a = String(l.source), b = String(l.destination);
      const k = pairKey(a, b);
      if (!map.has(k)) map.set(k, { a, b, km: Number(l.size), dirs: new Set() });
      map.get(k).dirs.add(a + '>' + b);
    }
    return [...map.values()];
  }

  function matchTopology(network) {
    const names = ((network && network.nodes) || []).map((n) => String(n.name));
    const links = undirectedLinks(network);
    for (const t of TOPOLOGIES) {
      if (t.nodes.length !== names.length || t.links.length !== links.length) continue;
      const set = new Set(t.links.map(([a, b]) => pairKey(a, b)));
      if (names.every((n) => t.nodes.find((x) => x.id === n)) && links.every((l) => set.has(pairKey(l.a, l.b)))) return t;
    }
    return null;
  }

  /** Simple deterministic force layout (Fruchterman–Reingold) for networks without coordinates. */
  function forceLayout(names, links) {
    const n = names.length;
    const P = names.map((_, i) => ({ x: Math.cos(2 * Math.PI * i / n) * 300, y: Math.sin(2 * Math.PI * i / n) * 300 }));
    if (n < 3) return P;
    const idx = new Map(names.map((nm, i) => [nm, i]));
    const E = links.map((l) => [idx.get(l.a), idx.get(l.b)]).filter(([a, b]) => a !== undefined && b !== undefined);
    const k = Math.sqrt((600 * 600) / n);
    let temp = 60;
    for (let it = 0; it < 400; it++) {
      const D = P.map(() => ({ x: 0, y: 0 }));
      for (let i = 0; i < n; i++) for (let j = i + 1; j < n; j++) {
        const dx = P[i].x - P[j].x, dy = P[i].y - P[j].y;
        const d = Math.max(0.01, Math.hypot(dx, dy));
        const f = (k * k) / d;
        D[i].x += dx / d * f; D[i].y += dy / d * f; D[j].x -= dx / d * f; D[j].y -= dy / d * f;
      }
      for (const [a, b] of E) {
        const dx = P[a].x - P[b].x, dy = P[a].y - P[b].y;
        const d = Math.max(0.01, Math.hypot(dx, dy));
        const f = (d * d) / k;
        D[a].x -= dx / d * f; D[a].y -= dy / d * f; D[b].x += dx / d * f; D[b].y += dy / d * f;
      }
      for (let i = 0; i < n; i++) {
        const d = Math.max(0.01, Math.hypot(D[i].x, D[i].y));
        P[i].x += D[i].x / d * Math.min(d, temp); P[i].y += D[i].y / d * Math.min(d, temp);
      }
      temp = Math.max(1, temp * 0.985);
    }
    return P;
  }

  /**
   * Coordinates of the nodes of a network: Map(name -> {x, y}) plus where they came
   * from ('file' = x/y fields, 'preset' = known topology, 'auto' = force layout).
   */
  function coordsFor(network) {
    const nodes = ((network && network.nodes) || []).map((n) => ({ name: String(n.name), x: Number(n.x), y: Number(n.y) }));
    const pos = new Map();
    if (nodes.length && nodes.every((n) => Number.isFinite(n.x) && Number.isFinite(n.y))) {
      for (const n of nodes) pos.set(n.name, { x: n.x, y: n.y });
      return { pos, source: 'file' };
    }
    const t = matchTopology(network);
    if (t) {
      for (const n of t.nodes) pos.set(n.id, { x: n.x, y: n.y });
      return { pos, source: 'preset', topology: t };
    }
    const names = nodes.map((n) => n.name);
    const P = forceLayout(names, undirectedLinks(network));
    names.forEach((nm, i) => pos.set(nm, P[i]));
    return { pos, source: 'auto' };
  }

  /**
   * Parte 39: QTND of one direction of a link, same rule as NetworkConfig.QKDConfig.qtndForLink: with
   * trustedNodeMode "perLink", an entry {link:"A-B"} (exact direction first, then the reverse) gives trustedNodes n
   * (n + 1 equal spans) or its own qtndKm; otherwise the global qtndKm.
   */
  function qtndForLink(qkd, source, destination, km) {
    const g = qkd ? Number(qkd.qtndKm) : NaN;
    if (!qkd || String(qkd.trustedNodeMode || 'global').toLowerCase() !== 'perlink' || !Array.isArray(qkd.trustedNodesPerLink)) return g;
    let exact = null, reverse = null;
    for (const e of qkd.trustedNodesPerLink) {
      if (!e || typeof e.link !== 'string') continue;
      const ab = e.link.trim().split(/\s*-\s*/);
      if (ab.length !== 2) continue;
      if (ab[0] === String(source) && ab[1] === String(destination)) exact = e;
      else if (ab[0] === String(destination) && ab[1] === String(source)) reverse = e;
    }
    const e = exact || reverse;
    if (!e) return g;
    const n = Number(e.trustedNodes);
    if (e.trustedNodes !== undefined && e.trustedNodes !== null && e.trustedNodes !== '' && Number.isInteger(n) && n >= 0 && km > 0) return km / (n + 1);
    const q = Number(e.qtndKm);
    return q > 0 ? q : g;
  }

  /** Model for figRender ('topo') drawing a network (no values): used by the Rede preview. */
  function topoPanel(network, title, extra) {
    const { pos } = coordsFor(network);
    const qkd = network && network.qkd && network.qkd.enabled ? network.qkd : null;
    const q = qkd ? Number(qkd.qtndKm) : 0;
    const qOf = (a, b, km) => { const v = qkd ? qtndForLink(qkd, a, b, km) : 0; return Number.isFinite(v) && v > 0 ? v : 0; };
    return Object.assign({
      title: title || '',
      nodes: [...pos.entries()].map(([id, p]) => ({ id, x: p.x, y: p.y })),
      links: undirectedLinks(network).map((l) => ({ a: l.a, b: l.b, km: l.km, both: l.dirs.size > 1, qtndAB: qOf(l.a, l.b, l.km), qtndBA: qOf(l.b, l.a, l.km) })),
      qtnd: Number.isFinite(q) && q > 0 ? q : 0, // Parte 27: trusted nodes every qtnd km
    }, extra || {});
  }

  /** nodes/links arrays for a predefined topology (both directions, same slots/spectrum). */
  function buildTopology(t, opts) {
    const tpl = Object.assign({ transmitters: 1000, receivers: 1000, regenerators: 0 }, opts.nodeTemplate || {});
    delete tpl.name; delete tpl.x; delete tpl.y;
    const nodes = t.nodes.map((n) => Object.assign({ name: n.id }, tpl, { x: n.x, y: n.y }));
    const links = [];
    for (const [a, b, km] of t.links) {
      for (const [s, d] of [[a, b], [b, a]]) links.push({ source: s, destination: d, slots: opts.slots, spectrum: opts.spectrum, size: km });
    }
    return { nodes, links };
  }

  // ------------------------------------------------------------ heat colours (green → yellow → orange → red)

  const HEAT_STOPS = [[0, [0, 166, 81]], [1 / 3, [255, 221, 0]], [2 / 3, [255, 140, 0]], [1, [215, 25, 28]]];
  function heatColor(t) {
    if (!Number.isFinite(t)) return '#9a9a9a';
    t = Math.max(0, Math.min(1, t));
    for (let i = 1; i < HEAT_STOPS.length; i++) {
      const [t1, c1] = HEAT_STOPS[i];
      if (t <= t1) {
        const [t0, c0] = HEAT_STOPS[i - 1];
        const f = (t - t0) / (t1 - t0);
        return 'rgb(' + c0.map((v, k) => Math.round(v + (c1[k] - v) * f)).join(',') + ')';
      }
    }
    return 'rgb(215,25,28)';
  }

  App.presets = {
    TOPOLOGIES, TOPOLOGY_GROUPS, relaysOf, CORES, CORE_KEYS, HEAT_STOPS, coresConfig, corePresetOf, coreLayout, undirectedLinks, matchTopology,
    coordsFor, topoPanel, buildTopology, heatColor, pairKey, qtndForLink,
  };
})(window.App);

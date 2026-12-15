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
    T('poti_v1', 'POTI (V1) Teresina, com derivações (30 nós, 30 enlaces) (BETA)', 'Rede metropolitana POTI (RNP, Teresina), versão V1: mapa com as derivações do cabo como nós (J2 a J7 = 25 a 30, pontos sem equipamento). Anel único com ramais. Nós: 1 PoP-PI, 2 FACIME, 3 CCS, 4 HGV, 5 CPTN, 6 HU, 7 EL-DIR, 8 EL-MAC, 9 SESAPI, 10 IFPI-S, 11 EL-CEN, 12 UAPI, 13 MDER, 14 IFPI-C, 15 CTU, 16 EMBRAPA, 17 NTI, 18 CCA, 19 EL-SAT, 20 IFPI-R, 21 UESPI-D, 22 IFPI-D, 23 EL-PPI, 24 SEDET, 25 J2, 26 J3, 27 J4, 28 J5, 29 J6, 30 J7', {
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
    T('poti', 'POTI (V2) Teresina, sem derivações (24 nós, 37 enlaces) (BETA)', 'Rede metropolitana POTI (RNP, Teresina), versão V2: sem as derivações do cabo. Nós: 1 PoP-PI, 2 FACIME, 3 CCS, 4 HGV, 5 CPTN, 6 HU, 7 EL-DIR, 8 EL-MAC, 9 SESAPI, 10 IFPI-S, 11 EL-CEN, 12 UAPI, 13 MDER, 14 IFPI-C, 15 CTU, 16 EMBRAPA, 17 NTI, 18 CCA, 19 EL-SAT, 20 IFPI-R, 21 UESPI-D, 22 IFPI-D, 23 EL-PPI, 24 SEDET', {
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
    T('remessa', 'REMESSA Salvador, protótipo (16 nós, 17 enlaces) (BETA)', 'Protótipo ilustrativo da rede metropolitana REMESSA (RNP, Salvador): pontos e ligações hipotéticos, km em linha reta x 1,3. Anel de 12 enlaces, 4 ramais e 1 enlace de malha (8-15). Nós: 1 PoP-BA (UFBA Ondina), 2 UFBA Federação, 3 UFBA Canela/Reitoria, 4 HUPES, 5 Nazaré (Mat. Climério), 6 Pelourinho (FMB), 7 IFBA Barbalho, 8 Brotas, 9 Candeal (Fiocruz), 10 UNEB Cabula, 11 Narandiba, 12 CAB, 13 Pituaçu, 14 Piatã (CIMATEC), 15 Iguatemi, 16 Rio Vermelho', {
      1: [130, 484], 2: [168, 463], 3: [54, 424], 4: [30, 459], 5: [175, 321], 6: [134, 275], 7: [217, 229], 8: [279, 356],
      9: [341, 392], 10: [472, 101], 11: [576, 158], 12: [666, 136], 13: [797, 172], 14: [970, 30], 15: [493, 314], 16: [265, 548]
    }, `1-2:0.89 2-3:2.46 3-5:3.23 5-6:1.26 6-7:1.93 7-8:2.88 8-10:6.51 10-12:4.01 12-13:2.77 13-15:6.84 15-16:6.64
        16-1:3.04 3-4:0.87 8-9:1.46 10-11:2.41 13-14:4.55 8-15:4.46`, 'metro'),
    // Parte 75: GigaCandanga Brasília (Brasília-DF · esquema 2020-11), grafo de nós e enlaces com km pelas ruas (OSRM). Topologias_metropolitanas_brasileiras_com_distancias_pelas_ruas.
    T('gigacandanga', 'GigaCandanga Brasília (101 nós, 108 enlaces)', 'Rede metropolitana GigaCandanga Brasília (Brasília-DF · esquema 2020-11), transcrita do esquema publicado. 101 nós (14 derivações), 108 enlaces, 540,1 km de cabo estimado pelas ruas. 40 posições estimadas a partir do esquema/vizinhos. km = rota de carro pelas ruas (OSRM/OpenStreetMap), estimativa do cabo. Tipos: [J] derivação do cabo, [C] concentrador, [P] previsto, [PoP] ponto de presença, [A] adesão. Nós: 1 POP - Brazlândia, 2 IESB - Ceilândia, 3 IFB - Taguatinga I, 4 IFB - Ceilândia, 5 UnB - CEM 04, 6 UnB - Ceilândia [C], 7 Embrapa - Hortaliças, 8 Embrapa - CTZL [P], 9 IFB - Samambaia, 10 FEPECS - Samambaia, 11 IFB - Recanto das Emas, 12 IFB - Riacho Fundo, 13 Embrapa - Sucupira, 14 IFB - Gama, 15 UnB - Gama [C], 16 POP - Santa Maria [P], 17 UnB - Práticas Jurídicas, 18 UNICEUB - Taguatinga, 19 IFB - Estrutural, 20 MCTIC - SPO [C], 21 UPIS [P], 22 AEB, 23 MD - HFA, 24 INMETRO, 25 AGU - Sede, 26 INEP [C], 27 CGEE, 28 EBC, 29 SECTI [P], 30 EBSERH, 31 SARAH, 32 IGESDF [P], 33 UnB - SCS, 34 UniCeub, 35 ANDIFES, 36 RNP [C], 37 MCTI-A, 38 EBSERH MEC, 39 MD - IPC, 40 CNPQ, 41 FNDE, 42 IBICT [P], 43 EMBRAPII, 44 BNB, 45 MCTIC (Esplanada, lado oeste), 46 MTE [P], 47 IFB - Reitoria (Esplanada), 48 MCTIC (Esplanada, lado leste), 49 CPRM, 50 MEC, 51 MD, 52 AGU-SAS, 53 MCTI-R, 54 MCTI-Q, 55 FINEP, 56 UnB - CPD [C], 57 UnBTV, 58 UnB - PCTEC, 59 CAPES, 60 EBSERH - Conteiner, 61 FEPECS, 62 INMET, 63 FNDE - DEBRA, 64 MCTI - 507 Norte, 65 UniCeub - Asa Norte, 66 UCB - Asa Norte, 67 EMBRAPA [C], 68 IFB - Granja do Torto, 69 UnB - HVET, 70 UnB - EEB, 71 IFB - Reitoria, 72 IESB - Asa Norte, 73 HUB, 74 FIOCRUZ, 75 SARAH - Lago Norte, 76 EMBRAPA - Cerrado, 77 UPIS - Campus II, 78 IFB - Planaltina, 79 UnB - Planaltina [C], 80 CENSIPAM, 81 ENAP, 82 IESB - Asa Sul, 83 CNE, 84 ESMPU, 85 UNB - Casa Niemayer, 86 UnB - FAL, 87 IFB - São Sebastião, 88 J - CTZL/IFB Gama (ramal previsto POP Santa Maria) [J], 89 J - ramal IFB Estrutural [J], 90 J - ramal UPIS [J], 91 J - ramal INMET (INEP-FNDE DEBRA) [J], 92 J - INMET/UniCeub Asa Norte/FEPECS [J], 93 J - EMBRAPA/Granja do Torto [J], 94 J - ramal SARAH Lago Norte [J], 95 J - ramal IFB Planaltina [J], 96 J - ramal UnB FAL [J], 97 J - Casa Niemayer/RNP/São Sebastião [J], 98 J - IFB São Sebastião/anel UnB Planaltina [J], 99 J - ESMPU/RNP [J], 100 J - ramal FIOCRUZ [J], 101 J - ramal HUB [J]', {1: [425, 45], 2: [343, 52], 3: [352, 83], 4: [305, 85], 5: [266, 99], 6: [235, 129], 7: [182, 135], 8: [149, 177], 9: [242, 173], 10: [225, 209], 11: [204, 238], 12: [186, 270], 13: [170, 301], 14: [109, 279], 15: [142, 327], 16: [99, 317], 17: [322, 146], 18: [293, 190], 19: [341, 204], 20: [326, 274], 21: [377, 293], 22: [410, 240], 23: [425, 190], 24: [455, 140], 25: [488, 118], 26: [529, 123], 27: [518, 166], 28: [515, 206], 29: [520, 243], 30: [480, 258], 31: [477, 312], 32: [470, 356], 33: [477, 390], 34: [462, 420], 35: [466, 454], 36: [458, 496], 37: [473, 534], 38: [455, 563], 39: [422, 576], 40: [410, 607], 41: [437, 632], 42: [476, 630], 43: [512, 644], 44: [493, 677], 45: [462, 699], 46: [483, 727], 47: [528, 739], 48: [566, 726], 49: [572, 690], 50: [601, 674], 51: [589, 641], 52: [610, 601], 53: [581, 577], 54: [611, 555], 55: [580, 532], 56: [610, 502], 57: [581, 473], 58: [577, 437], 59: [584, 402], 60: [588, 367], 61: [590, 331], 62: [569, 205], 63: [625, 146], 64: [631, 210], 65: [669, 237], 66: [710, 193], 67: [775, 187], 68: [790, 111], 69: [812, 85], 70: [783, 261], 71: [748, 327], 72: [716, 379], 73: [638, 438], 74: [706, 491], 75: [794, 344], 76: [888, 250], 77: [901, 289], 78: [895, 325], 79: [754, 396], 80: [321, 326], 81: [320, 365], 82: [344, 407], 83: [360, 439], 84: [396, 452], 85: [291, 437], 86: [204, 411], 87: [337, 524], 88: [109, 239], 89: [308, 234], 90: [372, 256], 91: [568, 140], 92: [600, 277], 93: [808, 159], 94: [826, 223], 95: [864, 337], 96: [222, 374], 97: [378, 487], 98: [506, 477], 99: [416, 496], 100: [663, 484], 101: [683, 437]}, `1-2:24.93 2-3:4.26 2-4:4.94 4-5:2.23 5-6:2.96 6-7:14.9 7-8:6.93 8-88:20.58 88-14:5.67 14-15:2.35 88-16:10.98 16-15:7.21 6-9:8.81 9-10:5.55 10-11:7.11 11-12:11.97 12-13:11.92 13-15:9.81 4-17:4.82 17-18:2.64 18-89:6.54 89-19:9.51 89-20:8.43 20-90:4.01 90-21:6.59 90-22:2.07 22-23:3.96 23-24:2.1 24-25:1.62 25-26:1.02 26-27:3.08 27-28:0.23 28-29:0.18 29-30:0.17 30-31:0.59 31-32:0.96 32-33:0.96 33-34:0.97 34-35:0.89 35-36:0.26 36-37:0.14 37-38:0.12 38-39:0.36 39-40:10.04 40-41:10.32 41-42:1.23 42-43:0.93 43-44:0.85 44-45:1.3 45-46:0.24 46-47:0.3 47-48:0.69 48-49:0.22 49-50:0.15 50-51:0.59 51-52:2.4 52-53:2.04 53-54:2.65 54-55:1.54 55-56:2.78 56-57:1.18 57-58:0.19 58-59:2.96 59-60:1.08 60-61:0.6 61-92:1.52 92-62:5.25 62-91:2.66 91-26:0.69 91-63:2.13 63-64:2.06 64-65:2.94 65-66:3.8 66-67:2.01 65-92:3.27 67-93:6.3 93-68:3.8 68-69:3.24 93-94:4.03 94-76:20.66 94-75:14.66 76-77:4.58 77-95:2.95 95-78:15.75 95-79:11.28 79-98:47.18 67-70:1.98 70-71:3.55 71-72:0.71 72-101:2.1 101-73:1.49 101-100:0.49 100-74:0.84 100-56:0.95 20-80:5.25 80-81:2.39 81-82:3.26 82-83:2.69 83-84:1.67 84-99:2.06 99-36:1.06 99-97:6.18 97-85:20.74 85-96:12.98 96-86:7.82 96-15:11.11 97-98:0.49 98-87:19.92`, 'metro'),
    // Parte 75: MetroGyn Goiânia (Goiânia-GO · esquema 2019-08), grafo de nós e enlaces com km pelas ruas (OSRM). Topologias_metropolitanas_brasileiras_com_distancias_pelas_ruas.
    T('metrogyn', 'MetroGyn Goiânia (58 nós, 61 enlaces)', 'Rede metropolitana MetroGyn Goiânia (Goiânia-GO · esquema 2019-08), transcrita do esquema publicado. 58 nós (12 derivações), 61 enlaces, 116,9 km de cabo estimado pelas ruas. 26 posições estimadas a partir do esquema/vizinhos. km = rota de carro pelas ruas (OSRM/OpenStreetMap), estimativa do cabo. Tipos: [J] derivação do cabo, [C] concentrador, [P] previsto, [PoP] ponto de presença, [A] adesão. Nós: 1 EMBRAPA, 2 EMATER, 3 UFG, 4 SEFAZ, 5 CRER, 6 SAMU Vila Nova, 7 UFG Planetário, 8 UEG (ESEFFEGO), 9 IFG, 10 Biblioteca Municipal Cora Coralina, 11 AMMA, 12 SENAC, 13 UFG, 14 SME, 15 SEAGRO, 16 SENAC, 17 PUC Área I, 18 SEE, 19 UFG NECASA, 20 PUC (Centro de Línguas), 21 UFG PoP, 22 UFG, 23 HGG, 24 SEMAH/SECIMA, 25 UFG Rádio, 26 DETRAN, 27 SEGPLAN, 28 ALEGO, 29 SECTEC, 30 PUC (Área IV), 31 FAPEG, 32 Reitoria IFG, 33 PUC Santa Casa, 34 IFGOIANO, 35 PUC Área V, 36 CPRM, 37 INMETRO, 38 HUGO, 39 Paço Municipal, 40 GoiásPREV / IPASGO, 41 AGEPEL, 42 SENAC, 43 SMT, 44 UEG (Laranjeiras), 45 PUC Área II, 46 CMTC, 47 J1 [J], 48 J2 [J], 49 J3 [J], 50 J4 [J], 51 J5 [J], 52 J6 [J], 53 J7 [J], 54 J8 [J], 55 J9 [J], 56 J10 [J], 57 J11 [J], 58 J12 [J]', {1: [540, 45], 2: [616, 95], 3: [585, 174], 4: [680, 223], 5: [643, 298], 6: [600, 357], 7: [534, 322], 8: [773, 391], 9: [483, 388], 10: [97, 519], 11: [444, 443], 12: [936, 499], 13: [687, 494], 14: [755, 541], 15: [828, 485], 16: [332, 471], 17: [651, 559], 18: [184, 520], 19: [544, 557], 20: [389, 547], 21: [840, 622], 22: [461, 624], 23: [294, 607], 24: [773, 701], 25: [222, 631], 26: [51, 656], 27: [346, 701], 28: [414, 702], 29: [490, 698], 30: [560, 716], 31: [667, 718], 32: [249, 838], 33: [149, 757], 34: [613, 830], 35: [807, 796], 36: [400, 841], 37: [492, 878], 38: [596, 934], 39: [844, 917], 40: [557, 997], 41: [903, 977], 42: [629, 1079], 43: [368, 1069], 44: [829, 1062], 45: [949, 1105], 46: [628, 452], 47: [728, 293], 48: [261, 539], 49: [364, 622], 50: [576, 632], 51: [646, 639], 52: [766, 621], 53: [874, 548], 54: [264, 774], 55: [464, 970], 56: [461, 1050], 57: [692, 1024], 58: [890, 860]}, `1-2:15.56 2-3:1.44 3-4:9.49 4-47:1.72 47-5:1.18 5-6:1.36 6-7:0.8 3-7:8.68 47-8:2.99 7-9:0.41 9-11:0.11 11-16:3.34 16-48:1.38 48-18:2.37 18-10:0.6 10-26:3.73 26-33:2.82 33-54:1.9 54-32:0.85 54-36:2.96 36-37:0.06 37-34:1.99 37-55:1.97 55-40:0.48 55-56:1.12 56-43:0.76 56-40:1.73 40-38:0.21 40-57:2.58 57-42:0.77 57-44:3.2 44-41:3.49 41-58:2.39 58-39:4.05 58-35:3.61 35-24:2.49 24-52:0.38 52-21:0.5 21-53:0.77 53-12:0.94 53-15:0.19 15-8:0.68 52-14:0.93 14-13:0.48 13-46:0.82 13-17:0.45 17-51:0.76 51-31:1.46 51-50:0.46 50-19:0.53 50-30:0.67 30-29:2.08 29-22:0.75 22-28:1.35 28-27:0.98 27-49:0.84 49-20:0.44 49-23:0.99 23-48:1.34 48-25:0.9 44-45:2.6`, 'metro'),
    // Parte 75: GigaNatal Natal (Natal-RN · esquema 2017-10), grafo de nós e enlaces com km pelas ruas (OSRM). Topologias_metropolitanas_brasileiras_com_distancias_pelas_ruas.
    T('giganatal', 'GigaNatal Natal (47 nós, 49 enlaces)', 'Rede metropolitana GigaNatal Natal (Natal-RN · esquema 2017-10), transcrita do esquema publicado. 47 nós (14 derivações), 49 enlaces, 85,7 km de cabo estimado pelas ruas. 21 posições estimadas a partir do esquema/vizinhos. km = rota de carro pelas ruas (OSRM/OpenStreetMap), estimativa do cabo. Tipos: [J] derivação do cabo, [C] concentrador, [P] previsto, [PoP] ponto de presença, [A] adesão. Nós: 1 UFRN PoP-RN [PoP], 2 UFRN Enfermagem, 3 UFRN SINFO, 4 UFRN Escola de Música, 5 INPE, 6 FUNPEC, 7 CaboTV, 8 COTIC, 9 Petrobrás, 10 CTGás, 11 CECAN, 12 UnP Unidade III, 13 UnP Unidade II, 14 UFRN Odonto, 15 IFRN Central, 16 UFRN D.Emergencia, 17 Hosp. Walfredo Gurgel, 18 HEMONORTE, 19 UFRN Torre TVU, 20 UFRN Museu, 21 IPEM, 22 LNCC 2, 23 Giselda, 24 UFRN Base Naval, 25 IFRN Cidade Alta, 26 UIRN, 27 UnP Unidade I, 28 EBSERH MEJC, 29 UFRN CCS, 30 EBSERH HUOL, 31 UFRN DOL, 32 UnP Unidade IV, 33 CLBI, 34 J-Base Naval/Giselda [J], 35 J-IPEM [J], 36 J-IPEM/diagonal [J], 37 J-Museu [J], 38 J-Cidade Alta/UIRN [J], 39 J-UnP II/III [J], 40 J-IFRN Central/D.Emergencia [J], 41 J-Odonto [J], 42 J-CaboTV/FUNPEC/INPE [J], 43 J-COTIC [J], 44 J-CTGás/Petrobrás [J], 45 J-DOL [J], 46 J-UnP IV [J], 47 J-CLBI [J]', {1: [637, 824], 2: [661, 725], 3: [731, 858], 4: [526, 888], 5: [478, 808], 6: [393, 758], 7: [304, 836], 8: [302, 683], 9: [84, 654], 10: [121, 546], 11: [162, 455], 12: [269, 473], 13: [408, 558], 14: [485, 617], 15: [522, 520], 16: [643, 453], 17: [678, 567], 18: [752, 510], 19: [776, 591], 20: [658, 355], 21: [438, 237], 22: [339, 265], 23: [191, 270], 24: [271, 147], 25: [528, 168], 26: [694, 229], 27: [529, 45], 28: [620, 78], 29: [728, 111], 30: [812, 238], 31: [916, 338], 32: [673, 1042], 33: [824, 1105], 34: [268, 224], 35: [418, 316], 36: [464, 396], 37: [567, 322], 38: [610, 201], 39: [368, 476], 40: [602, 514], 41: [587, 643], 42: [407, 849], 43: [254, 745], 44: [162, 641], 45: [868, 490], 46: [665, 974], 47: [834, 887]}, `34-23:0.87 34-24:1.88 34-22:0.7 22-35:1.47 21-35:0.3 35-36:1.09 36-37:1.65 36-39:1.24 37-20:1.08 37-38:1.63 38-25:0.84 38-26:0.32 38-28:1.55 28-27:1.21 28-29:0.53 29-30:0.42 30-45:2.19 45-31:1.76 45-47:18.72 39-12:1.31 39-13:1.19 12-11:2.21 11-10:1.8 10-44:0.73 44-9:0.37 44-43:1.78 43-8:0.49 43-7:0.87 7-42:1.14 42-6:0.75 42-5:0.24 42-4:0.68 4-1:0.98 4-46:4.47 46-32:0.35 46-47:11.63 47-33:3.27 1-3:0.53 1-2:0.92 2-41:2.72 41-14:0.79 14-13:0.42 41-17:1.69 17-40:0.05 40-15:0.82 40-16:0.52 17-18:1.35 18-19:0.52 17-19:1.68`, 'metro'),
    // Parte 75: RedeRio Metropolitana Rio de Janeiro (Rio de Janeiro-RJ · esquema 2023), grafo de nós e enlaces com km pelas ruas (OSRM). Topologias_metropolitanas_brasileiras_com_distancias_pelas_ruas.
    T('rederio', 'RedeRio Metropolitana Rio de Janeiro (140 nós, 149 enlaces)', 'Rede metropolitana RedeRio Metropolitana Rio de Janeiro (Rio de Janeiro-RJ · esquema 2023), transcrita do esquema publicado. 140 nós (2 derivações), 149 enlaces, 424,3 km de cabo estimado pelas ruas. 48 posições estimadas a partir do esquema/vizinhos. km = rota de carro pelas ruas (OSRM/OpenStreetMap), estimativa do cabo. Tipos: [J] derivação do cabo, [C] concentrador, [P] previsto, [PoP] ponto de presença, [A] adesão. Nós: 1 CEFET [PoP], 2 UERJ [PoP], 3 FIOCRUZ [PoP], 4 SARAH [PoP], 5 UFRJ [PoP], 6 SIX [PoP], 7 POP CBPF [PoP], 8 POP RNP [PoP], 9 PUC-RIO [PoP], 10 MIX [PoP], 11 LAN PoP [PoP], 12 juncao (ramal SARAH) [J], 13 juncao (Anel INTO) [J], 14 IHA, 15 IC, 16 UFRJ-MN, 17 UERJ-FEN, 18 CPII-SC, 19 RA VII, 20 RioÁguas, 21 IMFM, 22 MAST, 23 ON, 24 HMBR, 25 CEDERJ, 26 UERJ-PPC, 27 HFA, 28 CRE3A, 29 CPII-EN, 30 INCA III/IV, 31 9 IRLF, 32 COSIDEC, 33 UERJ-HUPE, 34 HFCF, 35 Pça. Niterói, 36 CPII-TJ, 37 HUGG-PG, 38 HUGG, 39 Pça. Bandeira, 40 ISE, 41 CMRJ, 42 IFRJ Reitoria, 43 IFRJ, 44 INTO, 45 INCA II, 46 GM SC, 47 CTAv, 48 INMETRO, 49 HMMC, 50 CAP UFRJ, 51 IMPA, 52 HFL, 53 JBRJ, 54 Embrapa, 55 Planetário, 56 HFI, 57 UFRJ-EEAN, 58 UFRJ-HESFA, 59 CPII, 60 UFRJ-O.V., 61 HSE, 62 INT, 63 MAR, 64 M. do Amanhã, 65 CRE1, 66 UFRRJ-PV, 67 FAPERJ, 68 UNI-RIO-PV, 69 FUNARTE, 70 UNI-RIO-RB, 71 PGM, 72 ABC, 73 Gustavo Capanema, 74 ANCINE, 75 DATASUS, 76 FBN, 77 MNBA, 78 UERJ-ESDI, 79 UFRJ-ENM, 80 ANCINE II, 81 Visa Zoonoses, 82 FINEP II, 83 UFRJ-IFCS, 84 Sub-Centro, 85 IFRJ Reitoria, 86 EBC, 87 IEC, 88 INCA, 89 UFRJ-FD, 90 UFRJ-HMF, 91 Uni-Rio-IB, 92 SECTI, 93 MHN, 94 ANM, 95 INAN, 96 UFRJ CAE, 97 IFF, 98 FINEP, 99 UERJ CCBLS, 100 SECT-RJ Startup, 101 MR-PC, 102 CNF, 103 CCOVF, 104 IPP, 105 UFRJ/MAT, 106 INES, 107 INC, 108 SPZS, 109 GM, 110 FCRB, 111 PC, 112 MRio, 113 CPII-Hm, 114 UERJ-CL, 115 RioLuz, 116 UNI-RIO, 117 FESP, 118 CNEN, 119 HMRF, 120 Pinel, 121 IBICT, 122 UNI-RIO TEC, 123 UNI-RIO, 124 UFRJ-PV, 125 IBC, 126 CETEM, 127 IEN, 128 HMSF, 129 HMdP, 130 FAETEC, 131 UNIFA, 132 Vila Militar, 133 CP II Realengo, 134 CEFET-Maria da Graça, 135 HFB, 136 PSdr.EAVL, 137 Rede Sarah, 138 FARMANGUINHOS, 139 CRHF, 140 IRD', {1: [359, 265], 2: [524, 210], 3: [650, 204], 4: [719, 205], 5: [745, 285], 6: [672, 402], 7: [500, 490], 8: [434, 444], 9: [331, 421], 10: [263, 354], 11: [178, 272], 12: [696, 234], 13: [248, 207], 14: [307, 240], 15: [278, 245], 16: [243, 245], 17: [256, 179], 18: [263, 146], 19: [239, 128], 20: [265, 100], 21: [290, 84], 22: [324, 80], 23: [342, 55], 24: [370, 68], 25: [391, 46], 26: [414, 69], 27: [437, 45], 28: [457, 67], 29: [484, 54], 30: [513, 67], 31: [502, 99], 32: [533, 100], 33: [532, 131], 34: [524, 162], 35: [498, 194], 36: [493, 225], 37: [467, 243], 38: [441, 224], 39: [428, 258], 40: [402, 240], 41: [388, 266], 42: [361, 235], 43: [329, 266], 44: [174, 143], 45: [179, 196], 46: [212, 219], 47: [106, 129], 48: [205, 315], 49: [271, 423], 50: [239, 443], 51: [229, 484], 52: [238, 522], 53: [267, 546], 54: [318, 528], 55: [332, 477], 56: [355, 446], 57: [315, 341], 58: [369, 337], 59: [430, 332], 60: [474, 330], 61: [507, 326], 62: [536, 313], 63: [555, 338], 64: [578, 314], 65: [602, 332], 66: [634, 323], 67: [645, 351], 68: [676, 354], 69: [708, 354], 70: [737, 361], 71: [720, 389], 72: [747, 410], 73: [783, 416], 74: [789, 446], 75: [803, 481], 76: [793, 518], 77: [781, 557], 78: [758, 592], 79: [722, 628], 80: [685, 655], 81: [644, 676], 82: [595, 692], 83: [540, 700], 84: [480, 701], 85: [445, 698], 86: [412, 692], 87: [375, 685], 88: [334, 673], 89: [265, 643], 90: [185, 575], 91: [169, 436], 92: [681, 308], 93: [861, 478], 94: [894, 474], 95: [514, 440], 96: [544, 423], 97: [575, 418], 98: [612, 431], 99: [654, 452], 100: [718, 463], 101: [629, 468], 102: [631, 498], 103: [661, 500], 104: [677, 525], 105: [649, 542], 106: [675, 563], 107: [653, 582], 108: [623, 583], 109: [628, 616], 110: [598, 611], 111: [582, 636], 112: [552, 637], 113: [543, 607], 114: [516, 624], 115: [496, 601], 116: [501, 572], 117: [517, 546], 118: [490, 531], 119: [475, 505], 120: [482, 467], 121: [422, 496], 122: [413, 525], 123: [405, 554], 124: [432, 567], 125: [449, 591], 126: [787, 225], 127: [817, 262], 128: [560, 178], 129: [579, 146], 130: [598, 117], 131: [621, 99], 132: [631, 71], 133: [658, 57], 134: [615, 176], 135: [689, 164], 136: [736, 153], 137: [778, 169], 138: [801, 142], 139: [831, 146], 140: [845, 117]}, `1-2:2.3 2-3:8.8 3-12:8.9 12-5:3.44 5-6:20.3 6-7:9.2 7-8:4.65 8-9:12.3 9-10:20.3 10-1:3.2 1-14:2.14 14-15:1.19 15-16:0.57 16-13:1.82 13-17:0.03 17-18:0.46 18-19:0.89 19-20:0.44 20-21:0.81 21-22:1.02 22-23:0.4 23-24:2.92 24-25:1.32 25-26:2.05 26-27:4.44 27-28:1.65 28-29:2.05 29-30:1.14 30-31:2.08 31-32:1.09 32-33:1.58 33-34:10.39 34-2:11.01 2-35:1.11 35-36:1.31 36-37:1.26 37-38:0.61 38-39:1.82 39-40:0.86 40-41:2.22 41-42:2.75 42-43:1.3 43-1:0.95 19-44:5.14 44-45:2.38 45-46:2.97 46-13:1.82 13-19:1.05 9-49:1.03 49-50:2.11 50-51:2.92 51-52:2.99 52-53:1.43 53-54:1.32 54-55:1.33 55-9:0.63 10-57:2.97 57-58:0.14 58-59:2.76 59-60:0.7 60-61:1.2 61-62:7.38 62-63:5.66 63-64:0.04 64-65:1.16 65-66:0.55 66-67:0.59 67-68:0.15 68-69:0.16 69-70:1.4 70-71:2.2 71-6:1.04 6-72:1.51 72-73:1.78 73-74:0.57 74-75:0.2 75-76:0.39 76-77:0.22 77-78:1.03 78-79:0.05 79-80:0.59 80-81:0.23 81-82:0.51 82-83:0.59 83-84:2.44 84-85:2.45 85-86:3.76 86-87:1.13 87-88:0.56 88-89:0.94 89-90:0.1 90-91:0.19 91-10:3.84 7-95:0.7 95-96:2.42 96-97:1.59 97-98:1.78 98-99:1.18 99-101:0.51 101-102:0.13 102-103:0.61 103-104:1.3 104-105:1.16 105-106:0.55 106-107:1.53 107-108:1.62 108-109:2.19 109-110:1.25 110-111:0.94 111-112:0.93 112-113:0.63 113-114:1.59 114-115:1.92 115-116:2.27 116-117:0.78 117-118:0.73 118-119:0.08 119-120:0.22 120-7:0.33 5-126:2.13 126-127:1.3 127-5:1.77 10-48:1.61 4-12:21.55 16-11:0.02 7-121:0.11 7-122:0.82 7-123:0.87 7-124:0.14 7-125:0.53 75-93:1.04 93-94:0.23 99-100:0.04 44-47:2.6 2-128:5.26 128-129:3.93 129-130:2.3 130-131:7.29 131-132:7.14 132-133:38.2 2-134:6.76 3-135:2.3 3-136:0.02 4-137:1.05 137-138:3.37 138-139:4.93 139-140:35.9 9-56:4.72 66-92:0.04`, 'metro'),
    // Parte 75: REMEP-FLN Florianópolis (Florianópolis-SC · esquema 2020-05), grafo de nós e enlaces com km pelas ruas (OSRM). Topologias_metropolitanas_brasileiras_com_distancias_pelas_ruas.
    T('remep_fln', 'REMEP-FLN Florianópolis (93 nós, 110 enlaces)', 'Rede metropolitana REMEP-FLN Florianópolis (Florianópolis-SC · esquema 2020-05), transcrita do esquema publicado. 93 nós (24 derivações), 110 enlaces, 278,9 km de cabo estimado pelas ruas. 58 posições estimadas a partir do esquema/vizinhos. km = rota de carro pelas ruas (OSRM/OpenStreetMap), estimativa do cabo. Tipos: [J] derivação do cabo, [C] concentrador, [P] previsto, [PoP] ponto de presença, [A] adesão. Nós: 1 PoP SJ [PoP], 2 IFSC SJ, 3 SES HR, 4 SES Instituto de Cardiologia, 5 SENAI São José [A], 6 SENAI Palhoça [A], 7 Unisul Ambulatório, 8 Unisul Pedra Branca, 9 IFSC Palhoça, 10 junção (SENAI São José) [J], 11 junção (SENAI Palhoça) [J], 12 junção continente sul [J], 13 junção (USJ) [J], 14 junção (INMETRO/CIDASC SJ) [J], 15 INMETRO, 16 CIDASC SJ, 17 Estácio de Sá (São José), 18 USJ [A], 19 junção (SES Hospital Florianópolis) [J], 20 SES Hospital Florianópolis, 21 junção Estreito [J], 22 junção (IFSC Continente) [J], 23 IFSC Continente, 24 IFSC Reitoria, 25 UDESC CEFID, 26 SENAI (unidade ilegível, ’SES’?) [A], 27 junção continente (Coqueiros) [J], 28 junção (SENAI ilegível) [J], 29 UFSC EAD, 30 junção oeste do Centro [J], 31 Unisul Dib Mussi, 32 SES Sede, 33 PoP SEF (rótulo ’Prd. SEF’, leitura incerta) [PoP], 34 Unisul Ilha Centro, 35 junção (Unisul Ilha Centro/SES Sede) [J], 36 junção diagonal UFSC EAD [J], 37 Unisociesc Florianópolis (leitura incerta), 38 ACAFE, 39 UFSC SEAD (leitura incerta), 40 UDESC (unidade ilegível), 41 SME/NTE, 42 UDESC Museu, 43 UFSC Centro Sapiens, 44 SED Garagem, 45 SED Sede, 46 UFSC (rótulo ’Labtrans’?, ilegível), 47 UFSC Centro (pode ser IFSC Centro), 48 PoP Centro [PoP], 49 junção (UFSC TV) [J], 50 UFSC TV, 51 ilegível (’C...ão II’) [A], 52 SES hospital (rótulo ilegível ’H?G’), 53 SAMU, 54 junção sul do Centro [J], 55 junção (ramal Ressacada) [J], 56 junção sul (ilegível I) [J], 57 junção (UFSC Ressacada) [J], 58 ilegível (’C...ão I’) [A], 59 UFSC Ressacada, 60 ilegível (’UNI... Vila ...’) [A], 61 UFSC LAPAD [A], 62 junção (Itacorubi oeste) [J], 63 Estácio de Sá – ASSESC, 64 junção (Estácio/FAPESC) [J], 65 FAPESC, 66 EPAGRI Sede, 67 UFSC CCA / Biblioteca, 68 ilegível (’LAB’?), 69 CIDASC Sede, 70 UDESC Itacorubi, 71 UFSC NEPAQ (leitura incerta), 72 PoP UDESC [PoP], 73 junção (PoP UDESC leste) [J], 74 junção (CIASC/SENAI FIESC) [J], 75 CIASC, 76 SENAI FIESC [A], 77 UFSC LCM [A], 78 junção (sul do CIASC) [J], 79 junção (SAMU/PoP UDESC) [J], 80 PoP UFSC (PoP-SC/RNP) [PoP], 81 UFSC Trindade, 82 UFSC Bridge, 83 UFSC HU, 84 UFSC Labtrans Trindade (leitura incerta), 85 FEPESE, 86 CERTI Trindade, 87 PoA Sapiens Parque [PoP], 88 CERTI Inovalab, 89 UFSC Fotovoltaica, 90 SENAI Inovação, 91 AMPRI (leitura incerta), 92 UFSC Abelhas (leitura incerta), 93 SENAI CTAI', {1: [358, 454], 2: [229, 475], 3: [252, 511], 4: [207, 518], 5: [232, 573], 6: [154, 501], 7: [172, 582], 8: [115, 470], 9: [88, 495], 10: [203, 564], 11: [143, 537], 12: [232, 426], 13: [202, 378], 14: [214, 322], 15: [174, 309], 16: [216, 274], 17: [258, 253], 18: [164, 380], 19: [269, 338], 20: [285, 292], 21: [312, 308], 22: [346, 352], 23: [331, 394], 24: [322, 442], 25: [318, 505], 26: [284, 393], 27: [261, 417], 28: [286, 462], 29: [414, 392], 30: [481, 321], 31: [459, 388], 32: [444, 428], 33: [483, 433], 34: [464, 478], 35: [426, 470], 36: [441, 505], 37: [448, 292], 38: [462, 350], 39: [490, 288], 40: [519, 334], 41: [519, 382], 42: [536, 429], 43: [518, 459], 44: [501, 493], 45: [515, 522], 46: [482, 563], 47: [565, 387], 48: [559, 472], 49: [554, 298], 50: [594, 335], 51: [547, 229], 52: [594, 244], 53: [656, 326], 54: [543, 555], 55: [663, 561], 56: [749, 581], 57: [752, 618], 58: [806, 584], 59: [706, 634], 60: [780, 643], 61: [744, 671], 62: [648, 279], 63: [685, 230], 64: [732, 201], 65: [742, 237], 66: [782, 262], 67: [753, 296], 68: [772, 320], 69: [807, 318], 70: [797, 378], 71: [749, 353], 72: [761, 395], 73: [822, 355], 74: [861, 354], 75: [854, 417], 76: [898, 397], 77: [912, 344], 78: [829, 470], 79: [712, 379], 80: [647, 397], 81: [680, 484], 82: [716, 465], 83: [663, 452], 84: [693, 434], 85: [658, 513], 86: [727, 498], 87: [816, 196], 88: [878, 87], 89: [897, 45], 90: [840, 89], 91: [810, 60], 92: [774, 117], 93: [772, 155]}, `1-2:0.98 1-3:0.74 3-4:0.39 4-10:2.89 5-10:1.2 10-7:2.28 7-11:2.2 6-11:1.33 11-8:2.88 8-9:1.86 1-12:1.62 12-13:1.43 18-13:0.19 13-14:1.63 15-14:2.79 16-14:0.92 14-19:3.21 20-19:0.15 19-21:1.05 17-21:3.7 21-22:2.06 22-23:0.67 23-24:0.25 24-25:1.76 19-27:2.94 12-27:4.08 27-28:0.96 26-28:2.17 28-25:1.33 22-29:2.43 1-80:13.62 30-29:0.37 30-62:7.91 30-38:1.54 29-36:1.62 36-54:3.09 36-35:1.75 35-32:2.26 35-34:1.79 37-38:0.78 37-39:0.8 38-33:0.78 39-40:0.37 40-41:0.6 41-42:0.75 33-32:0.41 32-31:0.21 33-34:0.31 33-43:0.53 42-43:0.09 33-44:0.49 44-45:0.13 45-46:1.06 45-48:1.14 42-48:0.95 48-47:0.58 47-49:2.13 49-50:1.84 49-51:1.18 51-52:2.16 52-53:2.31 53-79:2.74 48-54:3.36 54-55:6.97 55-86:7.59 55-56:3.93 56-58:0.87 56-57:6.71 57-59:1.16 57-60:3.55 60-61:2.7 62-63:1.26 62-67:1.33 63-64:0.72 65-64:0.78 64-66:1.6 64-92:17.19 64-93:3.68 66-67:0.08 67-68:0.1 68-71:0.95 67-69:0.39 69-70:0.59 70-72:0.3 67-73:1.28 72-73:0.8 73-74:1.14 75-74:1.03 76-74:0.32 76-77:0.75 74-87:24.65 74-78:2.42 75-78:2.78 78-86:3.12 72-79:1.16 79-80:2.48 72-80:2.86 84-82:0.57 82-81:0.64 85-81:0.83 81-80:0.72 83-80:0.81 80-86:0.35 80-87:25.8 87-88:1.24 88-89:0.56 87-90:4.74 90-91:1.96 91-92:7.92 92-93:13.75`, 'metro'),
    // Parte 75: REMESSA Salvador, topologia lógica 2017 (Salvador-BA · esquema 2017-03), grafo de nós e enlaces com km pelas ruas (OSRM). Topologias_metropolitanas_brasileiras_com_distancias_pelas_ruas.
    T('remessa_2017', 'REMESSA Salvador, topologia lógica 2017 (55 nós, 64 enlaces)', 'Rede metropolitana REMESSA Salvador, topologia lógica 2017 (Salvador-BA · esquema 2017-03), transcrita do esquema publicado. 55 nós (0 derivações), 64 enlaces, 192,8 km de cabo estimado pelas ruas. 16 posições estimadas a partir do esquema/vizinhos. km = rota de carro pelas ruas (OSRM/OpenStreetMap), estimativa do cabo. Tipos: [J] derivação do cabo, [C] concentrador, [P] previsto, [PoP] ponto de presença, [A] adesão. Nós: 1 FIEB, 2 BD-Remessa [PoP], 3 IFBA, 4 UNEB, 5 Unifacs-Rei, 6 Unifacs-Ode, 7 Promedica-HJV (oeste), 8 EBM-Brotas, 9 Fiocruz, 10 FRB, 11 Promedica-HJV, 12 Ucsal-Fed, 13 HSR-Garibaldi, 14 Cogel, 15 Ibametro, 16 EsFCEx, 17 IRDEB, 18 UFBA-R5, 19 Fapesb, 20 Uneb-Ct, 21 IFBaiano-Rei, 22 Unifacs-Paralela, 23 FRB-Area1, 24 HSR-SaoMarcos, 25 IAT, 26 Secti-Parque, 27 Senai-Cimatec, 28 Ucsal-Pitu, 29 EBM-Cabula, 30 HGRS, 31 Prodeb-CCB, 32 Prodeb, 33 Secti-Sede, 34 Defensoria-CAB, 35 Conder-Nar, 36 UFBA-Mae, 37 Conder-Pelo, 38 Ucsal-Lapa, 39 Ucsal-Palma, 40 Defensoria-JdBaiano, 41 Ucsal-Lapa (2), 42 MPBA-JdBaiano, 43 MPBA-Nazare, 44 HSI-Nazare, 45 UFBA-Poli, 46 UFBA-Rei, 47 IFBA-Rei, 48 UFBA-Ceao, 49 UFBA-Mas, 50 UFBA-Mco, 51 UFBA-Ext, 52 UFBA-Eco, 53 UFBA-AnaNeri, 54 Promedica-HC, 55 OSID', {1: [528, 385], 2: [331, 408], 3: [359, 217], 4: [498, 228], 5: [491, 504], 6: [444, 519], 7: [454, 455], 8: [412, 453], 9: [405, 543], 10: [477, 584], 11: [394, 595], 12: [325, 570], 13: [270, 563], 14: [286, 518], 15: [572, 548], 16: [600, 469], 17: [408, 403], 18: [335, 461], 19: [245, 496], 20: [667, 361], 21: [710, 306], 22: [625, 287], 23: [568, 224], 24: [668, 80], 25: [764, 72], 26: [862, 45], 27: [891, 103], 28: [787, 155], 29: [655, 160], 30: [569, 149], 31: [626, 400], 32: [619, 339], 33: [564, 322], 34: [646, 249], 35: [607, 183], 36: [329, 352], 37: [333, 267], 38: [245, 391], 39: [212, 350], 40: [262, 343], 41: [294, 310], 42: [262, 268], 43: [241, 207], 44: [302, 178], 45: [225, 458], 46: [151, 440], 47: [109, 399], 48: [134, 310], 49: [186, 240], 50: [279, 222], 51: [164, 363], 52: [209, 284], 53: [370, 142], 54: [393, 105], 55: [302, 74]}, `1-2:9.62 1-4:5.31 2-3:6.77 4-3:4.54 1-5:7.87 5-6:3.05 6-7:1.06 7-8:1.39 8-9:2.57 9-10:3.5 10-11:2.45 11-12:3.04 12-13:1.65 13-14:1.7 14-2:1 10-15:2.6 15-16:2.15 16-1:3.19 1-17:10.85 17-18:1.2 18-2:1.42 2-19:1.92 1-20:1.56 20-21:1.17 21-22:2.37 22-23:2.11 23-24:10.46 24-25:2.77 25-26:4.45 26-27:4.27 27-28:6.79 28-29:8.69 29-30:0.81 30-4:3.39 1-31:0.05 31-32:2.19 32-33:1.62 32-34:9.06 34-35:5.71 35-4:4.5 2-36:2.58 36-37:2.17 37-3:2.96 2-38:4.27 38-39:0.71 39-40:0.58 40-41:1.49 41-42:0.31 42-43:0.34 43-44:1.21 44-3:1.32 2-45:1.64 45-46:2.46 46-47:1.04 47-48:1.91 48-49:1.75 49-50:1.82 46-51:2.65 51-52:1.49 52-50:1.38 50-3:1.9 3-53:1.07 53-54:0.31 3-55:4.57`, 'metro'),
    // Parte 75: Redecomep Curitiba (Curitiba-PR · esquema 2020), grafo de nós e enlaces com km pelas ruas (OSRM). Topologias_metropolitanas_brasileiras_com_distancias_pelas_ruas.
    T('redecomep_cwb', 'Redecomep Curitiba (33 nós, 35 enlaces)', 'Rede metropolitana Redecomep Curitiba (Curitiba-PR · esquema 2020), transcrita do esquema publicado. 33 nós (7 derivações), 35 enlaces, 101,4 km de cabo estimado pelas ruas. 11 posições estimadas a partir do esquema/vizinhos. km = rota de carro pelas ruas (OSRM/OpenStreetMap), estimativa do cabo. Tipos: [J] derivação do cabo, [C] concentrador, [P] previsto, [PoP] ponto de presença, [A] adesão. Nós: 1 UFPR Centro Politécnico / PoP-RNP [PoP], 2 Embrapa Florestas, 3 Junção Embrapa/Agrárias/Pinhais [J], 4 Junção Parque da Ciência/Canguiri [J], 5 Parque da Ciência Newton Freire Maia, 6 UFPR Fazenda Canguiri, 7 UFPR Agrárias, 8 Junção Agrárias/FAP [J], 9 FAP (Faculdade de Artes do Paraná), 10 IPEM/INMETRO, 11 CELEPAR, 12 JUCEPAR, 13 UFPR Reitoria, 14 UFPR Santos Andrade, 15 UFPR RFFSA, 16 UFPR Artes, 17 UTFPR Ecoville, 18 CITS, 19 TECPAR, 20 Fiocruz (ICC - Instituto Carlos Chagas), 21 UTFPR Neoville, 22 UFPR SEPT, 23 UTFPR Centro, 24 IFPR, 25 Junção derivação IFPR [J], 26 PUC-PR, 27 Junção PUC-PR/CIETEP/PoP [J], 28 Junção derivação Fundação Araucária [J], 29 Fundação Araucária, 30 LACTEC CIETEP, 31 SETI, 32 Junção SETI/eixo Agrárias-PoP [J], 33 LACTEC Leme', {1: [717, 722], 2: [724, 45], 3: [700, 148], 4: [838, 220], 5: [918, 219], 6: [904, 300], 7: [554, 252], 8: [605, 368], 9: [666, 326], 10: [642, 257], 11: [420, 260], 12: [352, 325], 13: [442, 389], 14: [345, 407], 15: [354, 478], 16: [241, 474], 17: [102, 507], 18: [92, 624], 19: [172, 730], 20: [82, 742], 21: [333, 767], 22: [567, 779], 23: [336, 588], 24: [436, 564], 25: [418, 641], 26: [512, 696], 27: [616, 707], 28: [610, 629], 29: [578, 551], 30: [676, 596], 31: [738, 542], 32: [707, 486], 33: [775, 616]}, `2-3:4.21 3-4:7.68 4-5:1.41 4-6:1.44 3-7:12.28 7-11:3.53 7-8:0.78 8-9:1.29 9-10:0.7 8-32:3.7 32-33:1.33 33-1:4.01 32-31:0.7 31-30:0.92 30-28:0.95 28-29:1.03 28-27:1.09 27-26:1.63 27-1:3.67 11-12:1.68 12-14:0.69 14-13:0.73 14-15:2.09 14-16:2.93 15-16:2.92 16-17:8.49 17-18:4.45 18-19:4.71 19-20:0.19 19-21:2.8 21-22:11.96 22-1:0.65 23-25:1.9 25-24:0.95 25-26:1.95`, 'metro'),
    // Parte 75: POTI Teresina, km pelas ruas (Teresina-PI · esquema), grafo de nós e enlaces com km pelas ruas (OSRM). Topologias_metropolitanas_brasileiras_com_distancias_pelas_ruas.
    T('poti_ruas', 'POTI Teresina, km pelas ruas (31 nós, 31 enlaces)', 'Rede metropolitana POTI Teresina, km pelas ruas (Teresina-PI · esquema), transcrita do esquema publicado. 31 nós (7 derivações), 31 enlaces, 62,3 km de cabo estimado pelas ruas. 15 posições estimadas a partir do esquema/vizinhos. km = rota de carro pelas ruas (OSRM/OpenStreetMap), estimativa do cabo. Tipos: [J] derivação do cabo, [C] concentrador, [P] previsto, [PoP] ponto de presença, [A] adesão. Nós: 1 FAPEPI / PoP-PI [PoP], 2 EMBRAPA, 3 UFPI-CCA, 4 UFPI-NTI (Campus principal), 5 UFPI-HU, 6 UESPI-CTU, 7 UESPI-CPTN Pirajá, 8 HGV, 9 IFPI-CENTRO, 10 UFPI-CCS, 11 UESPI-FACIME, 12 MDER - Evangelina Rosa, 13 SEDET, 14 UAPI, 15 Eletrobrás Centro, 16 IFPI SUL, 17 SESAPI, 18 Eletrobrás Macaúba, 19 Eletrobrás Parque Piauí, 20 Eletrobrás Dirceu, 21 UESPI-Dirceu, 22 IFPI Dirceu, 23 IFPI-Reitoria, 24 Eletrobrás Satélite, 25 junção (ramal EMBRAPA) [J], 26 junção (HU / ramal NTI-CCA / descida leste) [J], 27 junção (NTI / CCA) [J], 28 junção (Satélite / Reitoria / anel) [J], 29 junção (derivação UESPI-Dirceu) [J], 30 junção (derivação IFPI Dirceu) [J], 31 junção (ramal Parque Piauí) [J]', {1: [450, 504], 2: [360, 45], 3: [649, 47], 4: [512, 73], 5: [480, 188], 6: [87, 273], 7: [194, 247], 8: [288, 319], 9: [234, 379], 10: [368, 368], 11: [421, 431], 12: [558, 484], 13: [215, 467], 14: [310, 509], 15: [226, 551], 16: [244, 623], 17: [312, 683], 18: [539, 661], 19: [426, 785], 20: [700, 634], 21: [867, 496], 22: [913, 577], 23: [866, 340], 24: [851, 247], 25: [322, 170], 26: [611, 213], 27: [588, 118], 28: [762, 324], 29: [789, 467], 30: [797, 575], 31: [417, 694]}, `7-6:1.51 7-25:3 25-2:4 25-5:2.56 5-26:1.06 26-27:0.67 27-4:0.49 27-3:1.53 26-28:4.78 28-24:3.08 28-23:2.6 28-29:5.28 29-21:0.09 29-30:0.57 30-22:2.79 30-20:1.08 20-18:5.76 18-31:2.41 31-19:3.34 31-17:1.07 17-16:2.75 16-15:0.73 15-14:0.7 14-13:0.62 14-1:1.99 1-12:1.92 1-11:1.06 11-10:0.28 10-8:0.02 8-9:0.93 8-7:3.59`, 'metro'),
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

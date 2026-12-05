// Fusionne deux comptes Qwix : remplace OLD_UID par NEW_UID dans toutes les parties
// (players, hostId, playerNames, sheets, whiteDone), pour que les stats et l'historique suivent.
//
// Usage (depuis le dossier tools/) :
//   npm install firebase-admin
//   node merge-account.js <chemin/cle-service.json> <OLD_UID> <NEW_UID>          # aperçu, n'écrit rien
//   node merge-account.js <chemin/cle-service.json> <OLD_UID> <NEW_UID> --apply  # applique
//
// La clé de service se télécharge dans la console Firebase :
// Paramètres du projet > Comptes de service > Générer une nouvelle clé privée. Ne jamais la committer.
const { initializeApp, cert } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");

const [keyPath, oldUid, newUid, flag] = process.argv.slice(2);
if (!keyPath || !oldUid || !newUid) {
  console.error("Usage : node merge-account.js <cle.json> <OLD_UID> <NEW_UID> [--apply]");
  process.exit(1);
}
const apply = flag === "--apply";

initializeApp({ credential: cert(require(require("path").resolve(keyPath))) });
const db = getFirestore();

const rename = (map, from, to) => {
  if (!map || !(from in map)) return map;
  const { [from]: value, ...rest } = map;
  return { ...rest, [to]: value };
};
const swap = (list) => (list || []).map((u) => (u === oldUid ? newUid : u));

(async () => {
  const snap = await db.collection("games").where("players", "array-contains", oldUid).get();
  console.log(`${snap.size} partie(s) contiennent ${oldUid}.`);
  for (const doc of snap.docs) {
    const g = doc.data();
    if (g.players.includes(newUid)) {
      console.log(`  ! ${doc.id} « ${g.name} » : les deux comptes y jouent, ignorée.`);
      continue;
    }
    const update = {
      players: swap(g.players),
      whiteDone: swap(g.whiteDone),
      hostId: g.hostId === oldUid ? newUid : g.hostId,
      playerNames: rename(g.playerNames, oldUid, newUid),
      sheets: rename(g.sheets, oldUid, newUid),
    };
    console.log(`  ${apply ? "✔" : "·"} ${doc.id} « ${g.name} » (${g.status})`);
    // update() remplace chaque champ en entier : les anciennes clés disparaissent des maps.
    if (apply) await doc.ref.update(update);
  }
  console.log(apply ? "Terminé." : "Aperçu seulement : relance avec --apply pour écrire.");
})().catch((e) => {
  console.error(e);
  process.exit(1);
});

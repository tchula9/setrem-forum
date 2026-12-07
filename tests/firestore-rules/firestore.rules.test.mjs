// Testes das regras do Cloud Firestore do SETREM Fórum (../../firestore.rules) no emulador.
// Os dados do app são gravados exatamente como FirebaseForumRepository / FirebaseAuthRepository gravam:
// lotes (writeBatch) e transações (runTransaction) do SDK web modular, com serverTimestamp() e increment().

import { readFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { afterAll, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from '@firebase/rules-unit-testing';
import {
  Timestamp,
  collection,
  collectionGroup,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  increment,
  query,
  runTransaction,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
  writeBatch,
} from 'firebase/firestore';

const here = dirname(fileURLToPath(import.meta.url));
// RULES_FILE permite testar uma cópia alterada das regras (teste de mutação); o padrão é o arquivo do projeto.
const RULES_PATH = process.env.RULES_FILE ? resolve(process.env.RULES_FILE) : resolve(here, '../../firestore.rules');

// ---------------------------------------------------------------------------------------------
// Perfis de teste (uid, e-mail do token e perfil gravado em users/{uid})
// ---------------------------------------------------------------------------------------------
const alice = { uid: 'alice', email: 'alice@setrem.com.br', name: 'Alice Souza', handle: 'alice', course: 'Direito' };
// E-mail com maiúsculas e subdomínio: o handle derivado precisa ser "bob.silva".
const bob = { uid: 'bob', email: 'Bob.Silva@Aluno.SETREM.com.br', name: 'Bob Silva', handle: 'bob.silva', course: 'Ciência da Computação' };
const carol = { uid: 'carol', email: 'carol@setrem.com.br', name: 'Carol Lima', handle: 'carol', course: 'Administração' };

const CATEGORIES = [
  'geral', 'matricula', 'financeiro', 'ead', 'biblioteca', 'estagio', 'ti',
  'administracao', 'agro', 'saude', 'educacao', 'direito', 'eventos',
];

let testEnv;

beforeAll(async () => {
  if (!process.env.FIRESTORE_EMULATOR_HOST) {
    throw new Error('FIRESTORE_EMULATOR_HOST ausente: rode via "npm test" (firebase emulators:exec).');
  }
  const [host, port] = process.env.FIRESTORE_EMULATOR_HOST.split(':');
  testEnv = await initializeTestEnvironment({
    projectId: 'demo-setrem',
    firestore: { rules: readFileSync(RULES_PATH, 'utf8'), host, port: Number(port) },
  });
});

afterAll(async () => {
  await testEnv?.cleanup();
});

// ---------------------------------------------------------------------------------------------
// Contextos e dados
// ---------------------------------------------------------------------------------------------

/** Firestore autenticado como o perfil, com e-mail verificado (padrão) ou não. */
const as = (p, { verified = true, email = p.email } = {}) =>
  testEnv.authenticatedContext(p.uid, { email, email_verified: verified }).firestore();

const asToken = (uid, email, verified = true) =>
  testEnv.authenticatedContext(uid, { email, email_verified: verified }).firestore();

const anon = () => testEnv.unauthenticatedContext().firestore();

/** Escreve fora das regras (dados iniciais e ajustes de cenário). */
async function admin(fn) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await fn(ctx.firestore());
  });
}

const adminSet = (path, data) => admin((db) => setDoc(doc(db, path), data));
const adminUpdate = (path, data) => admin((db) => updateDoc(doc(db, path), data));

const profileDoc = (p) => ({
  name: p.name, handle: p.handle, course: p.course, bio: '', createdAt: Timestamp.now(),
});

/** Mesmos campos de FirebaseForumRepository.postData (createdAt fica a cargo do chamador). */
const postFields = (p, text, category, parentId, rootId) => ({
  authorId: p.uid,
  authorName: p.name,
  authorHandle: p.handle,
  authorCourse: p.course,
  text,
  category,
  parentId,
  rootId,
  replyCount: 0,
  replyOp: null,
  likeCount: 0,
  solutionId: null,
});

const seededPost = (p, text, category, parentId, rootId, over = {}) => ({
  ...postFields(p, text, category, parentId, rootId),
  createdAt: Timestamp.now(),
  ...over,
});

/** Documento de post como o app envia (com serverTimestamp), mais sobrescritas para os casos negativos. */
const newPost = (p, text, category, parentId, rootId, over = {}) => ({
  ...postFields(p, text, category, parentId, rootId),
  createdAt: serverTimestamp(),
  ...over,
});

/** Mesmos campos de FirebaseForumRepository.notificationData. */
const notifData = (type, from, postId, rootId, snippet, over = {}) => ({
  type,
  fromUid: from.uid,
  fromName: from.name,
  postId,
  rootId,
  snippet,
  createdAt: serverTimestamp(),
  read: false,
  ...over,
});

const TEXT_Q1 = 'Como faço a matrícula?';
const TEXT_R1 = 'Resposta do Bob';
const TEXT_R2 = 'Resposta da Carol';
const TEXT_Q2 = 'Pergunta do Bob';
const TEXT_R3 = 'Resposta da Carol no fio do Bob';

/**
 * q1 (alice, matricula) com r1 (bob) e r2 (carol); q2 (bob, geral) com r3 (carol); notificação n1 para alice.
 * Contadores coerentes com os filhos.
 */
async function seed() {
  await admin(async (db) => {
    for (const p of [alice, bob, carol]) await setDoc(doc(db, 'users', p.uid), profileDoc(p));
    await setDoc(doc(db, 'posts/q1'), seededPost(alice, TEXT_Q1, 'matricula', null, 'q1', { replyCount: 2, replyOp: 'r2' }));
    await setDoc(doc(db, 'posts/r1'), seededPost(bob, TEXT_R1, 'matricula', 'q1', 'q1'));
    await setDoc(doc(db, 'posts/r2'), seededPost(carol, TEXT_R2, 'matricula', 'q1', 'q1'));
    await setDoc(doc(db, 'posts/q2'), seededPost(bob, TEXT_Q2, 'geral', null, 'q2', { replyCount: 1, replyOp: 'r3' }));
    await setDoc(doc(db, 'posts/r3'), seededPost(carol, TEXT_R3, 'geral', 'q2', 'q2'));
    await setDoc(doc(db, 'users/alice/notifications/n1'), {
      type: 'REPLY', fromUid: 'bob', fromName: bob.name, postId: 'r1', rootId: 'q1',
      snippet: TEXT_R1, createdAt: Timestamp.now(), read: false,
    });
  });
}

beforeEach(async () => {
  await testEnv.clearFirestore();
  await seed();
});

/** Resposta + replyCount/replyOp na raiz + notificação REPLY, como createPost faz. */
function replyBatch(db, me, o = {}) {
  const id = o.id ?? 'r9';
  const text = o.text ?? 'Minha resposta';
  const root = o.root ?? 'q1';
  const category = o.category ?? 'matricula';
  const notifyUid = o.notifyUid ?? 'alice';
  const b = writeBatch(db);
  b.set(doc(db, 'posts', id), newPost(me, text, category, o.parentId ?? root, o.rootId ?? root, o.post));
  if (o.bump !== false) {
    b.update(doc(db, 'posts', root), o.rootUpdate ?? { replyCount: increment(1), replyOp: id });
  }
  if (o.notif !== false) {
    b.set(
      doc(db, 'users', notifyUid, 'notifications', o.notifId ?? `REPLY_${id}`),
      notifData('REPLY', me, id, o.rootId ?? root, o.snippet ?? text, o.notifOver),
    );
  }
  return b;
}

/** toggleLike (curtir): like + likeCount+1 + notificação LIKE para o autor, em transação. */
function likeTx(db, me, postId, o = {}) {
  return runTransaction(db, async (tx) => {
    const postRef = doc(db, 'posts', postId);
    const likeUid = o.likeDocId ?? me.uid;
    const likeRef = doc(db, 'posts', postId, 'likes', likeUid);
    const post = (await tx.get(postRef)).data();
    await tx.get(likeRef);
    if (o.like !== false) {
      tx.set(likeRef, { uid: o.likeUidField ?? me.uid, createdAt: serverTimestamp(), ...o.likeExtra });
    }
    if (o.count !== false) tx.update(postRef, { likeCount: increment(o.delta ?? 1) });
    if (o.notif !== false) {
      tx.set(
        doc(db, 'users', post.authorId, 'notifications', o.notifId ?? `LIKE_${postId}_${me.uid}`),
        notifData('LIKE', me, postId, post.rootId, o.snippet ?? post.text, o.notifOver),
      );
    }
  });
}

// =============================================================================================
// 1. Domínio e verificação de e-mail
// =============================================================================================
describe('1. domínio e verificação do e-mail (leitura de users/alice)', () => {
  const read = (db) => getDoc(doc(db, 'users/alice'));

  it('nega leitura sem autenticação', async () => {
    await assertFails(read(anon()));
  });

  it('nega leitura com e-mail institucional NÃO verificado', async () => {
    await assertFails(read(asToken('x', 'a@setrem.com.br', false)));
  });

  it('nega leitura quando o token não tem e-mail', async () => {
    await assertFails(read(testEnv.authenticatedContext('x', { email_verified: true }).firestore()));
  });

  it('nega leitura quando email_verified vem como string "true"', async () => {
    await assertFails(read(asToken('x', 'a@setrem.com.br', 'true')));
  });

  it.each([
    'a@evilsetrem.com.br',
    'a@setrem.com.br.evil.com',
    'a@setrem.com.brx',
    'a@gmail.com',
    'a@.setrem.com.br',
    'a@xsetrem.com.br',
    'a@setrem.com',
    'a@b@setrem.com.br',
    '@setrem.com.br',
    'setrem.com.br',
  ])('nega leitura para %s (verificado)', async (email) => {
    await assertFails(read(asToken('x', email, true)));
  });

  it.each([
    'a@setrem.com.br',
    'a@aluno.setrem.com.br',
    'a@x.y.setrem.com.br',
    'A@SETREM.COM.BR',
    'Fulano.Tal@Aluno.Setrem.Com.Br',
  ])('permite leitura para %s (verificado)', async (email) => {
    await assertSucceeds(read(asToken('x', email, true)));
  });

  it('permite ler posts com e-mail verificado e nega sem verificação', async () => {
    await assertSucceeds(getDoc(doc(as(alice), 'posts/q1')));
    await assertFails(getDoc(doc(as(alice, { verified: false }), 'posts/q1')));
  });
});

// =============================================================================================
// 2. users
// =============================================================================================
describe('2. users', () => {
  const newUser = { uid: 'dave', email: 'Dave.Test+x@Setrem.com.br' };
  const goodProfile = (over = {}) => ({
    name: 'Dave Test', handle: 'dave.testx', course: 'Direito', bio: '', createdAt: serverTimestamp(), ...over,
  });

  it('permite criar o próprio perfil ANTES da verificação, com handle derivado do e-mail (maiúsculas e "+" removidos: dave.test+x -> dave.testx)', async () => {
    const db = asToken(newUser.uid, newUser.email, false);
    await assertSucceeds(setDoc(doc(db, 'users/dave'), goodProfile()));
  });

  it('permite criar o próprio perfil depois da verificação', async () => {
    const db = asToken(newUser.uid, newUser.email, true);
    await assertSucceeds(setDoc(doc(db, 'users/dave'), goodProfile()));
  });

  it('nega criar perfil com handle forjado ("reitoria")', async () => {
    const db = asToken(newUser.uid, newUser.email, false);
    await assertFails(setDoc(doc(db, 'users/dave'), goodProfile({ handle: 'reitoria' })));
  });

  it('nega criar perfil com handle em maiúsculas (não é o derivado)', async () => {
    const db = asToken(newUser.uid, newUser.email, false);
    await assertFails(setDoc(doc(db, 'users/dave'), goodProfile({ handle: 'Dave.Test' })));
  });

  it('nega criar perfil com o campo email', async () => {
    const db = asToken(newUser.uid, newUser.email, false);
    await assertFails(setDoc(doc(db, 'users/dave'), goodProfile({ email: 'dave.test+x@setrem.com.br' })));
  });

  it('nega criar perfil com campo extra (ex.: admin)', async () => {
    const db = asToken(newUser.uid, newUser.email, false);
    await assertFails(setDoc(doc(db, 'users/dave'), goodProfile({ admin: true })));
  });

  it('nega criar perfil sem campo obrigatório (bio)', async () => {
    const db = asToken(newUser.uid, newUser.email, false);
    const { bio, ...semBio } = goodProfile();
    await assertFails(setDoc(doc(db, 'users/dave'), semBio));
  });

  it('nega criar perfil de OUTRO uid', async () => {
    const db = asToken(newUser.uid, newUser.email, false);
    await assertFails(setDoc(doc(db, 'users/zed'), goodProfile()));
  });

  it('nega criar perfil com createdAt do cliente (não é serverTimestamp)', async () => {
    const db = asToken(newUser.uid, newUser.email, false);
    await assertFails(setDoc(doc(db, 'users/dave'), goodProfile({ createdAt: Timestamp.now() })));
  });

  it('nega criar perfil com nome vazio ou acima de 50 caracteres', async () => {
    const db = asToken(newUser.uid, newUser.email, false);
    await assertFails(setDoc(doc(db, 'users/dave'), goodProfile({ name: '' })));
    await assertFails(setDoc(doc(db, 'users/dave'), goodProfile({ name: 'x'.repeat(51) })));
  });

  it('nega criar perfil com e-mail fora do domínio mesmo com handle correto', async () => {
    const db = asToken('eve', 'eve@evilsetrem.com.br', false);
    await assertFails(setDoc(doc(db, 'users/eve'), goodProfile({ handle: 'eve' })));
  });

  it('permite o dono atualizar name, course e bio', async () => {
    await assertSucceeds(updateDoc(doc(as(alice), 'users/alice'), { name: 'Alice S.', course: 'TI', bio: 'oi' }));
  });

  it('nega atualizar handle (imutável)', async () => {
    await assertFails(updateDoc(doc(as(alice), 'users/alice'), { handle: 'reitoria' }));
  });

  it('nega atualizar createdAt (imutável)', async () => {
    await assertFails(updateDoc(doc(as(alice), 'users/alice'), { createdAt: serverTimestamp() }));
  });

  it('nega atualizar adicionando o campo email', async () => {
    await assertFails(updateDoc(doc(as(alice), 'users/alice'), { email: 'alice@setrem.com.br' }));
  });

  it('nega atualizar bio acima de 160 e nome vazio', async () => {
    await assertFails(updateDoc(doc(as(alice), 'users/alice'), { bio: 'x'.repeat(161) }));
    await assertFails(updateDoc(doc(as(alice), 'users/alice'), { name: '' }));
  });

  it('nega atualizar perfil de outro usuário', async () => {
    await assertFails(updateDoc(doc(as(bob), 'users/alice'), { name: 'Hackeada' }));
  });

  it('nega atualizar o próprio perfil sem e-mail verificado', async () => {
    await assertFails(updateDoc(doc(as(alice, { verified: false }), 'users/alice'), { bio: 'oi' }));
  });

  it('nega excluir perfil (próprio ou alheio)', async () => {
    await assertFails(deleteDoc(doc(as(alice), 'users/alice')));
    await assertFails(deleteDoc(doc(as(bob), 'users/alice')));
  });

  // Decisão registrada: a regra é "allow read" (get + list) para qualquer usuário verificado,
  // porque os perfis são públicos (sem e-mail) e a tela de perfil lê users/{uid} de terceiros.
  it('REGISTRO: listar users é permitido a qualquer usuário verificado e negado a não verificado/anônimo', async () => {
    const snap = await assertSucceeds(getDocs(collection(as(carol), 'users')));
    expect(snap.size).toBe(3);
    await assertFails(getDocs(collection(as(carol, { verified: false }), 'users')));
    await assertFails(getDocs(collection(anon(), 'users')));
  });

  it('o perfil lido não contém e-mail', async () => {
    const snap = await assertSucceeds(getDoc(doc(as(carol), 'users/alice')));
    expect(Object.keys(snap.data()).sort()).toEqual(['bio', 'course', 'createdAt', 'handle', 'name']);
  });
});

// =============================================================================================
// 3. posts
// =============================================================================================
describe('3. posts: perguntas', () => {
  const question = (me = alice, over = {}) => newPost(me, 'Nova pergunta', 'ti', null, 'qn', over);

  it('permite pergunta válida (todas as chaves exatas, contadores 0, replyOp/solutionId null)', async () => {
    await assertSucceeds(setDoc(doc(as(alice), 'posts/qn'), question()));
  });

  it.each(CATEGORIES)('permite pergunta na categoria "%s"', async (cat) => {
    await assertSucceeds(setDoc(doc(as(alice), 'posts/qn'), question(alice, { category: cat })));
  });

  it('permite pergunta com exatamente 500 caracteres', async () => {
    await assertSucceeds(setDoc(doc(as(alice), 'posts/qn'), question(alice, { text: 'a'.repeat(500) })));
  });

  it('usa o perfil de bob (e-mail com maiúsculas/subdomínio) sem problemas', async () => {
    await assertSucceeds(setDoc(doc(as(bob), 'posts/qn'), question(bob)));
  });

  it('nega pergunta de usuário com e-mail não verificado', async () => {
    await assertFails(setDoc(doc(as(alice, { verified: false }), 'posts/qn'), question()));
  });

  it.each([
    ['categoria fora da lista', { category: 'hackers' }],
    ['categoria vazia', { category: '' }],
    ['categoria com maiúscula', { category: 'TI' }],
    ['authorCourse diferente do perfil', { authorCourse: 'Medicina' }],
    ['authorName diferente do perfil', { authorName: 'Reitoria' }],
    ['authorHandle diferente do perfil', { authorHandle: 'reitoria' }],
    ['authorId de outro usuário', { authorId: 'bob' }],
    ['texto com 501 caracteres', { text: 'a'.repeat(501) }],
    ['texto vazio', { text: '' }],
    ['texto não string', { text: 123 }],
    ['likeCount inflado', { likeCount: 100 }],
    ['replyCount inflado', { replyCount: 5 }],
    ['solutionId preenchido', { solutionId: 'r1' }],
    ['replyOp preenchido', { replyOp: 'r1' }],
    ['createdAt do cliente', { createdAt: Timestamp.fromDate(new Date('2020-01-01')) }],
    ['rootId diferente do id do post', { rootId: 'q1' }],
    ['campo extra (pinned)', { pinned: true }],
  ])('nega pergunta com %s', async (_nome, over) => {
    await assertFails(setDoc(doc(as(alice), 'posts/qn'), question(alice, over)));
  });

  it('nega pergunta sem um campo obrigatório (category)', async () => {
    const { category, ...semCategoria } = question();
    await assertFails(setDoc(doc(as(alice), 'posts/qn'), semCategoria));
  });

  it('nega edição do texto da própria pergunta', async () => {
    await assertFails(updateDoc(doc(as(alice), 'posts/q1'), { text: 'editado' }));
  });

  it('nega alterar campos do autor/categoria depois de criada', async () => {
    await assertFails(updateDoc(doc(as(alice), 'posts/q1'), { category: 'ti' }));
    await assertFails(updateDoc(doc(as(alice), 'posts/q1'), { authorCourse: 'Medicina' }));
  });
});

describe('3. posts: respostas (lote resposta + replyCount/replyOp + notificação REPLY)', () => {
  it('permite o lote completo de resposta de terceiro (post + replyCount+1/replyOp + notificação REPLY)', async () => {
    await assertSucceeds(replyBatch(as(carol), carol).commit());
  });

  it('o lote completo grava replyCount=3 e replyOp=r9 na raiz', async () => {
    await replyBatch(as(carol), carol).commit();
    await admin(async (db) => {
      const d = (await getDoc(doc(db, 'posts/q1'))).data();
      expect(d.replyCount).toBe(3);
      expect(d.replyOp).toBe('r9');
    });
  });

  it('permite resposta do próprio autor da pergunta (sem notificação)', async () => {
    await assertSucceeds(replyBatch(as(alice), alice, { notif: false }).commit());
  });

  it('permite resposta sem notificação (a regra não obriga a notificação)', async () => {
    await assertSucceeds(replyBatch(as(carol), carol, { notif: false }).commit());
  });

  it('nega resposta sem o replyCount+1 na pergunta', async () => {
    await assertFails(replyBatch(as(carol), carol, { bump: false }).commit());
  });

  it('nega resposta com replyCount+1 mas replyOp apontando para outro id', async () => {
    await assertFails(
      replyBatch(as(carol), carol, { rootUpdate: { replyCount: increment(1), replyOp: 'outro' } }).commit(),
    );
  });

  it('nega resposta com replyCount+2', async () => {
    await assertFails(
      replyBatch(as(carol), carol, { rootUpdate: { replyCount: increment(2), replyOp: 'r9' } }).commit(),
    );
  });

  it('nega resposta com categoria diferente da raiz', async () => {
    await assertFails(replyBatch(as(carol), carol, { category: 'ti' }).commit());
  });

  it('nega resposta cujo rootId difere do parentId', async () => {
    await assertFails(replyBatch(as(carol), carol, { rootId: 'q2' }).commit());
  });

  it('nega resposta a uma resposta (parentId aponta para um post que não é pergunta)', async () => {
    // A raiz do fio (q1) é atualizada, mas o parentId/rootId usam r1 (uma resposta).
    const db = as(carol);
    const b = writeBatch(db);
    b.set(doc(db, 'posts/r9'), newPost(carol, 'x', 'matricula', 'r1', 'r1'));
    b.update(doc(db, 'posts/r1'), { replyCount: increment(1), replyOp: 'r9' });
    await assertFails(b.commit());
  });

  it('nega duas respostas novas no mesmo lote com um único replyCount+1 (contador subcontado)', async () => {
    const db = as(carol);
    const b = replyBatch(db, carol, { notif: false });
    b.set(doc(db, 'posts/r8'), newPost(carol, 'segunda', 'matricula', 'q1', 'q1'));
    await assertFails(b.commit());
  });

  it('nega resposta que declara contadores inflados (likeCount 9)', async () => {
    await assertFails(replyBatch(as(carol), carol, { post: { likeCount: 9 } }).commit());
  });

  it('nega resposta com authorCourse forjado', async () => {
    await assertFails(replyBatch(as(carol), carol, { post: { authorCourse: 'Medicina' } }).commit());
  });

  it('nega resposta a uma pergunta inexistente', async () => {
    const db = as(carol);
    const b = writeBatch(db);
    b.set(doc(db, 'posts/r9'), newPost(carol, 'x', 'matricula', 'fantasma', 'fantasma'));
    await assertFails(b.commit());
  });

  it('nega replyCount +1 avulso (sem resposta no lote)', async () => {
    await assertFails(updateDoc(doc(as(carol), 'posts/q1'), { replyCount: increment(1), replyOp: 'r9' }));
  });

  it('nega replyCount +1 avulso sem replyOp', async () => {
    await assertFails(updateDoc(doc(as(carol), 'posts/q1'), { replyCount: increment(1) }));
  });

  it('nega replyCount -1 avulso (sem exclusão da resposta)', async () => {
    await assertFails(updateDoc(doc(as(carol), 'posts/q1'), { replyCount: increment(-1), replyOp: 'r1' }));
  });

  it('nega replyCount +1 com replyOp apontando para uma resposta que JÁ existe (reaproveitar replyOp)', async () => {
    await assertFails(updateDoc(doc(as(carol), 'posts/q1'), { replyCount: increment(1), replyOp: 'r1' }));
  });

  it('nega zerar replyCount avulso', async () => {
    await assertFails(updateDoc(doc(as(alice), 'posts/q1'), { replyCount: 0, replyOp: 'r1' }));
  });
});

// =============================================================================================
// 4. likes
// =============================================================================================
describe('4. likes ("útil")', () => {
  it('permite curtir: like + likeCount+1 + notificação LIKE (transação)', async () => {
    await assertSucceeds(likeTx(as(carol), carol, 'q1'));
    await admin(async (db) => {
      expect((await getDoc(doc(db, 'posts/q1'))).data().likeCount).toBe(1);
      expect((await getDoc(doc(db, 'posts/q1/likes/carol'))).exists()).toBe(true);
    });
  });

  it('permite curtir sem notificação (curtir o próprio post, por exemplo)', async () => {
    await assertSucceeds(likeTx(as(alice), alice, 'q1', { notif: false }));
  });

  it('nega likeCount+1 sem criar o like', async () => {
    await assertFails(updateDoc(doc(as(carol), 'posts/q1'), { likeCount: increment(1) }));
  });

  it('nega criar o like sem likeCount+1', async () => {
    await assertFails(likeTx(as(carol), carol, 'q1', { count: false, notif: false }));
  });

  it('nega like em nome de outro uid (documento likes/bob criado por carol)', async () => {
    await assertFails(likeTx(as(carol), carol, 'q1', { likeDocId: 'bob', notif: false }));
  });

  it('nega like com campo uid diferente do autenticado', async () => {
    await assertFails(likeTx(as(carol), carol, 'q1', { likeUidField: 'bob', notif: false }));
  });

  it('nega like com campo extra', async () => {
    await assertFails(likeTx(as(carol), carol, 'q1', { likeExtra: { peso: 10 }, notif: false }));
  });

  it('nega likeCount+2 com um único like', async () => {
    await assertFails(likeTx(as(carol), carol, 'q1', { delta: 2, notif: false }));
  });

  it('nega curtir duas vezes (o like já existe: seria update, que não existe nas regras)', async () => {
    await adminSet('posts/q1/likes/carol', { uid: 'carol', createdAt: Timestamp.now() });
    await adminUpdate('posts/q1', { likeCount: 1 });
    await assertFails(likeTx(as(carol), carol, 'q1', { notif: false }));
  });

  it('nega curtir sem e-mail verificado', async () => {
    await assertFails(likeTx(as(carol, { verified: false }), carol, 'q1', { notif: false }));
  });

  describe('descurtir', () => {
    beforeEach(async () => {
      await adminSet('posts/q1/likes/carol', { uid: 'carol', createdAt: Timestamp.now() });
      await adminUpdate('posts/q1', { likeCount: 1 });
    });

    const unlike = (db, o = {}) =>
      runTransaction(db, async (tx) => {
        const postRef = doc(db, 'posts/q1');
        await tx.get(postRef);
        await tx.get(doc(db, 'posts/q1/likes/carol'));
        if (o.del !== false) tx.delete(doc(db, 'posts/q1/likes/carol'));
        if (o.count !== false) tx.update(postRef, { likeCount: increment(o.delta ?? -1) });
      });

    it('permite descurtir: apagar o like + likeCount-1', async () => {
      await assertSucceeds(unlike(as(carol)));
    });

    it('nega apagar o like sem decrementar o likeCount', async () => {
      await assertFails(unlike(as(carol), { count: false }));
    });

    it('nega likeCount-1 sem apagar o like', async () => {
      await assertFails(unlike(as(carol), { del: false }));
    });

    it('nega decrementar likeCount em -2', async () => {
      await assertFails(unlike(as(carol), { delta: -2 }));
    });

    it('nega outro usuário apagar o like de carol', async () => {
      await assertFails(deleteDoc(doc(as(bob), 'posts/q1/likes/carol')));
    });

    it('nega outro usuário decrementar likeCount (não tem like próprio)', async () => {
      await assertFails(updateDoc(doc(as(bob), 'posts/q1'), { likeCount: increment(-1) }));
    });
  });
});

// =============================================================================================
// 5. solução
// =============================================================================================
describe('5. solução da pergunta', () => {
  /** setSolution: update de solutionId + notificação SOLUTION (se a resposta não é do próprio autor). */
  function solutionBatch(db, me, replyId, o = {}) {
    const b = writeBatch(db);
    b.update(doc(db, 'posts', o.question ?? 'q1'), { solutionId: replyId });
    if (replyId !== null && o.notif !== false) {
      const reply = o.reply ?? { author: 'bob', text: TEXT_R1 };
      b.set(
        doc(db, 'users', o.notifyUid ?? reply.author, 'notifications', o.notifId ?? `SOLUTION_${replyId}`),
        notifData('SOLUTION', me, replyId, o.question ?? 'q1', o.snippet ?? reply.text, o.notifOver),
      );
    }
    return b;
  }

  it('permite o autor da pergunta marcar a resposta do fio (+ notificação SOLUTION)', async () => {
    await assertSucceeds(solutionBatch(as(alice), alice, 'r1').commit());
  });

  it('permite marcar sem notificação', async () => {
    await assertSucceeds(solutionBatch(as(alice), alice, 'r1', { notif: false }).commit());
  });

  it('permite trocar a solução de r1 para r2 (com notificação à Carol)', async () => {
    await adminUpdate('posts/q1', { solutionId: 'r1' });
    await assertSucceeds(
      solutionBatch(as(alice), alice, 'r2', { reply: { author: 'carol', text: TEXT_R2 } }).commit(),
    );
  });

  it('nega outro usuário marcar a solução', async () => {
    await assertFails(solutionBatch(as(carol), carol, 'r1', { notif: false }).commit());
    await assertFails(updateDoc(doc(as(bob), 'posts/q1'), { solutionId: 'r1' }));
  });

  it('nega marcar como solução uma resposta de OUTRO fio', async () => {
    await assertFails(updateDoc(doc(as(alice), 'posts/q1'), { solutionId: 'r3' }));
  });

  it('nega marcar como solução um id inexistente', async () => {
    await assertFails(updateDoc(doc(as(alice), 'posts/q1'), { solutionId: 'fantasma' }));
  });

  it('nega marcar a própria pergunta como solução', async () => {
    await assertFails(updateDoc(doc(as(alice), 'posts/q1'), { solutionId: 'q1' }));
  });

  it('nega marcar solução em uma resposta (solutionId só em perguntas) mesmo pelo autor da resposta', async () => {
    await assertFails(updateDoc(doc(as(bob), 'posts/r1'), { solutionId: 'r1' }));
  });

  it('nega alterar solutionId junto com outro campo', async () => {
    await assertFails(updateDoc(doc(as(alice), 'posts/q1'), { solutionId: 'r1', category: 'ti' }));
  });

  it('permite desmarcar a solução (solutionId -> null)', async () => {
    await adminUpdate('posts/q1', { solutionId: 'r1' });
    await assertSucceeds(updateDoc(doc(as(alice), 'posts/q1'), { solutionId: null }));
  });

  it('nega outro usuário desmarcar a solução', async () => {
    await adminUpdate('posts/q1', { solutionId: 'r1' });
    await assertFails(updateDoc(doc(as(carol), 'posts/q1'), { solutionId: null }));
  });
});

// =============================================================================================
// 6. notificações
// =============================================================================================
describe('6. notificações', () => {
  const nref = (db, uid, id = 'nx') => doc(db, 'users', uid, 'notifications', id);

  describe('forja de notificação sem o evento no mesmo lote', () => {
    it('nega REPLY avulsa para uma resposta que já existe', async () => {
      await assertFails(setDoc(nref(as(carol), 'alice', 'REPLY_r2'), notifData('REPLY', carol, 'r2', 'q1', TEXT_R2)));
    });

    it('nega REPLY avulsa para uma resposta inexistente', async () => {
      await assertFails(setDoc(nref(as(carol), 'alice', 'REPLY_fantasma'), notifData('REPLY', carol, 'fantasma', 'q1', 'oi')));
    });

    it('nega REPLY avulsa mesmo que a resposta seja criada em OUTRO lote antes', async () => {
      await replyBatch(as(carol), carol, { notif: false }).commit();
      await assertFails(setDoc(nref(as(carol), 'alice', 'REPLY_r9'), notifData('REPLY', carol, 'r9', 'q1', 'Minha resposta')));
    });

    it('nega LIKE avulsa (sem criar o like)', async () => {
      await assertFails(setDoc(nref(as(carol), 'alice', 'LIKE_q1_carol'), notifData('LIKE', carol, 'q1', 'q1', TEXT_Q1)));
    });

    it('nega SOLUTION avulsa de quem não é autor da pergunta', async () => {
      await assertFails(setDoc(nref(as(carol), 'bob', 'SOLUTION_r1'), notifData('SOLUTION', carol, 'r1', 'q1', TEXT_R1)));
    });

    it('nega SOLUTION avulsa do autor da pergunta sem marcar a solução no lote', async () => {
      await assertFails(setDoc(nref(as(alice), 'bob', 'SOLUTION_r1'), notifData('SOLUTION', alice, 'r1', 'q1', TEXT_R1)));
    });

    it('nega SOLUTION se a resposta JÁ era a solução (não é um evento novo)', async () => {
      await adminUpdate('posts/q1', { solutionId: 'r1' });
      await assertFails(setDoc(nref(as(alice), 'bob', 'SOLUTION_r1'), notifData('SOLUTION', alice, 'r1', 'q1', TEXT_R1)));
    });

    it('nega tipo desconhecido (ex.: ADMIN)', async () => {
      await assertFails(setDoc(nref(as(carol), 'alice', 'ADMIN_q1'), notifData('ADMIN', carol, 'q1', 'q1', TEXT_Q1)));
    });

    it('nega notificação para si mesmo', async () => {
      await assertFails(setDoc(nref(as(carol), 'carol', 'LIKE_q1_carol'), notifData('LIKE', carol, 'q1', 'q1', TEXT_Q1)));
    });
  });

  describe('campos da notificação válida', () => {
    it('permite o lote de resposta com a notificação padrão (linha de base)', async () => {
      await assertSucceeds(replyBatch(as(carol), carol).commit());
    });

    it('nega snippet diferente do texto completo (REPLY)', async () => {
      await assertFails(replyBatch(as(carol), carol, { snippet: 'Texto diferente' }).commit());
    });

    it('nega snippet truncado (REPLY): precisa ser o texto COMPLETO', async () => {
      await assertFails(replyBatch(as(carol), carol, { text: 'Resposta longa de verdade', snippet: 'Resposta lon' }).commit());
    });

    it('nega snippet diferente do texto do post (LIKE)', async () => {
      await assertFails(likeTx(as(carol), carol, 'q1', { snippet: 'phishing: acesse http://evil' }));
    });

    it('nega fromUid de outro usuário', async () => {
      await assertFails(replyBatch(as(carol), carol, { notifOver: { fromUid: 'bob' } }).commit());
    });

    it('nega fromName forjado', async () => {
      await assertFails(replyBatch(as(carol), carol, { notifOver: { fromName: 'Reitoria' } }).commit());
    });

    it('nega notificação já marcada como lida (read: true)', async () => {
      await assertFails(replyBatch(as(carol), carol, { notifOver: { read: true } }).commit());
    });

    it('nega notificação com campo extra', async () => {
      await assertFails(replyBatch(as(carol), carol, { notifOver: { link: 'http://evil' } }).commit());
    });

    it('nega notificação com createdAt do cliente', async () => {
      await assertFails(replyBatch(as(carol), carol, { notifOver: { createdAt: Timestamp.fromDate(new Date('2020-01-01')) } }).commit());
    });

    it('nega notificação com rootId diferente do post', async () => {
      await assertFails(replyBatch(as(carol), carol, { notifOver: { rootId: 'q2' } }).commit());
    });

    it('nega REPLY enviada para quem NÃO é o autor da pergunta (caixa do bob)', async () => {
      await assertFails(replyBatch(as(carol), carol, { notifyUid: 'bob' }).commit());
    });

    it('nega REPLY com postId de outra resposta (r2, já existente) em vez da criada no lote', async () => {
      await assertFails(replyBatch(as(carol), carol, { notifOver: { postId: 'r2' }, snippet: TEXT_R2 }).commit());
    });

    it('nega LIKE enviada para quem não é o autor do post curtido', async () => {
      const db = as(carol);
      await assertFails(
        runTransaction(db, async (tx) => {
          await tx.get(doc(db, 'posts/q1'));
          await tx.get(doc(db, 'posts/q1/likes/carol'));
          tx.set(doc(db, 'posts/q1/likes/carol'), { uid: 'carol', createdAt: serverTimestamp() });
          tx.update(doc(db, 'posts/q1'), { likeCount: increment(1) });
          tx.set(nref(db, 'bob', 'LIKE_q1_carol'), notifData('LIKE', carol, 'q1', 'q1', TEXT_Q1));
        }),
      );
    });

    it('permite a notificação LIKE legítima (linha de base)', async () => {
      await assertSucceeds(likeTx(as(carol), carol, 'q1'));
    });

    it('permite a notificação SOLUTION legítima (linha de base)', async () => {
      const db = as(alice);
      const b = writeBatch(db);
      b.update(doc(db, 'posts/q1'), { solutionId: 'r1' });
      b.set(nref(db, 'bob', 'SOLUTION_r1'), notifData('SOLUTION', alice, 'r1', 'q1', TEXT_R1));
      await assertSucceeds(b.commit());
    });

    it('nega SOLUTION com snippet diferente do texto da resposta', async () => {
      const db = as(alice);
      const b = writeBatch(db);
      b.update(doc(db, 'posts/q1'), { solutionId: 'r1' });
      b.set(nref(db, 'bob', 'SOLUTION_r1'), notifData('SOLUTION', alice, 'r1', 'q1', 'outro texto'));
      await assertFails(b.commit());
    });

    it('nega SOLUTION enviada para quem não é o autor da resposta', async () => {
      const db = as(alice);
      const b = writeBatch(db);
      b.update(doc(db, 'posts/q1'), { solutionId: 'r1' });
      b.set(nref(db, 'carol', 'SOLUTION_r1'), notifData('SOLUTION', alice, 'r1', 'q1', TEXT_R1));
      await assertFails(b.commit());
    });
  });

  describe('leitura, leitura marcada e exclusão', () => {
    it('permite o dono ler a própria notificação e listar as suas', async () => {
      await assertSucceeds(getDoc(nref(as(alice), 'alice', 'n1')));
      await assertSucceeds(getDocs(collection(as(alice), 'users/alice/notifications')));
    });

    it('nega ler a notificação de outro usuário (get e list)', async () => {
      await assertFails(getDoc(nref(as(bob), 'alice', 'n1')));
      await assertFails(getDocs(collection(as(bob), 'users/alice/notifications')));
    });

    it('nega ler a própria notificação sem e-mail verificado', async () => {
      await assertFails(getDoc(nref(as(alice, { verified: false }), 'alice', 'n1')));
    });

    it('permite marcar read no próprio documento', async () => {
      await assertSucceeds(updateDoc(nref(as(alice), 'alice', 'n1'), { read: true }));
    });

    it('permite marcar várias como lidas em lote (como markNotificationsRead)', async () => {
      await adminSet('users/alice/notifications/n2', {
        type: 'LIKE', fromUid: 'carol', fromName: carol.name, postId: 'q1', rootId: 'q1',
        snippet: TEXT_Q1, createdAt: Timestamp.now(), read: false,
      });
      const db = as(alice);
      const b = writeBatch(db);
      b.update(nref(db, 'alice', 'n1'), { read: true });
      b.update(nref(db, 'alice', 'n2'), { read: true });
      await assertSucceeds(b.commit());
    });

    it('nega marcar read na notificação de outro usuário', async () => {
      await assertFails(updateDoc(nref(as(bob), 'alice', 'n1'), { read: true }));
    });

    it('nega alterar outros campos (snippet, type, fromName)', async () => {
      await assertFails(updateDoc(nref(as(alice), 'alice', 'n1'), { snippet: 'adulterado' }));
      await assertFails(updateDoc(nref(as(alice), 'alice', 'n1'), { type: 'SOLUTION' }));
      await assertFails(updateDoc(nref(as(alice), 'alice', 'n1'), { fromName: 'Reitoria' }));
    });

    it('nega read junto com outro campo', async () => {
      await assertFails(updateDoc(nref(as(alice), 'alice', 'n1'), { read: true, snippet: 'x' }));
    });

    it('nega read com valor que não é booleano', async () => {
      await assertFails(updateDoc(nref(as(alice), 'alice', 'n1'), { read: 'sim' }));
    });

    it('permite o dono excluir a própria notificação e nega a de outro', async () => {
      await assertFails(deleteDoc(nref(as(bob), 'alice', 'n1')));
      await assertSucceeds(deleteDoc(nref(as(alice), 'alice', 'n1')));
    });
  });
});

// =============================================================================================
// 7. exclusão
// =============================================================================================
describe('7. exclusão de posts', () => {
  /** deletePost de resposta: delete + replyCount-1/replyOp (+ solutionId null se era a solução). */
  function deleteReplyBatch(db, replyId, rootId, o = {}) {
    const b = writeBatch(db);
    b.delete(doc(db, 'posts', replyId));
    b.update(doc(db, 'posts', rootId), o.update ?? { replyCount: increment(-1), replyOp: replyId });
    return b;
  }

  it('permite o autor excluir a própria pergunta', async () => {
    await assertSucceeds(deleteDoc(doc(as(alice), 'posts/q1')));
  });

  it('permite excluir a pergunta com suas respostas em lote (como o app: respostas primeiro, depois a pergunta)', async () => {
    const db = as(alice);
    const b1 = writeBatch(db);
    b1.delete(doc(db, 'posts/r1'));
    b1.delete(doc(db, 'posts/r2'));
    await assertSucceeds(b1.commit());
    const b2 = writeBatch(db);
    b2.delete(doc(db, 'posts/q1'));
    await assertSucceeds(b2.commit());
  });

  it('permite o autor excluir a própria resposta com replyCount-1/replyOp', async () => {
    await assertSucceeds(deleteReplyBatch(as(bob), 'r1', 'q1').commit());
    await admin(async (db) => {
      const d = (await getDoc(doc(db, 'posts/q1'))).data();
      expect(d.replyCount).toBe(1);
      expect(d.replyOp).toBe('r1');
    });
  });

  it('permite o autor da pergunta excluir resposta de terceiro no próprio fio (com -1)', async () => {
    await assertSucceeds(deleteReplyBatch(as(alice), 'r2', 'q1').commit());
  });

  it('permite o autor da pergunta excluir resposta de terceiro no próprio fio (só o delete)', async () => {
    await assertSucceeds(deleteDoc(doc(as(alice), 'posts/r2')));
  });

  it('nega terceiro excluir resposta alheia', async () => {
    await assertFails(deleteDoc(doc(as(carol), 'posts/r1')));
    await assertFails(deleteReplyBatch(as(carol), 'r1', 'q1').commit());
  });

  it('nega terceiro excluir pergunta alheia', async () => {
    await assertFails(deleteDoc(doc(as(carol), 'posts/q1')));
  });

  it('nega o autor da pergunta A excluir resposta em fio de OUTRA pergunta (q2 é do bob)', async () => {
    await assertFails(deleteDoc(doc(as(alice), 'posts/r3')));
  });

  it('nega excluir sem e-mail verificado', async () => {
    await assertFails(deleteDoc(doc(as(alice, { verified: false }), 'posts/q1')));
  });

  it('nega -1 no replyCount com replyOp diferente da resposta excluída', async () => {
    await assertFails(
      deleteReplyBatch(as(bob), 'r1', 'q1', { update: { replyCount: increment(-1), replyOp: 'r2' } }).commit(),
    );
  });

  it('nega -2 no replyCount ao excluir uma resposta', async () => {
    await assertFails(
      deleteReplyBatch(as(bob), 'r1', 'q1', { update: { replyCount: increment(-2), replyOp: 'r1' } }).commit(),
    );
  });

  it('nega -1 no replyCount quando a resposta NÃO é excluída no lote', async () => {
    const db = as(bob);
    const b = writeBatch(db);
    b.update(doc(db, 'posts/q1'), { replyCount: increment(-1), replyOp: 'r1' });
    await assertFails(b.commit());
  });

  describe('resposta marcada como solução', () => {
    beforeEach(async () => {
      await adminUpdate('posts/q1', { solutionId: 'r1' });
    });

    it('permite excluir a resposta-solução com replyCount-1, replyOp e solutionId -> null', async () => {
      await assertSucceeds(
        deleteReplyBatch(as(bob), 'r1', 'q1', {
          update: { replyCount: increment(-1), replyOp: 'r1', solutionId: null },
        }).commit(),
      );
      await admin(async (db) => {
        const d = (await getDoc(doc(db, 'posts/q1'))).data();
        expect(d.solutionId).toBeNull();
        expect(d.replyCount).toBe(1);
      });
    });

    it('permite o autor da pergunta excluir a resposta-solução de terceiro com solutionId -> null', async () => {
      await assertSucceeds(
        deleteReplyBatch(as(alice), 'r1', 'q1', {
          update: { replyCount: increment(-1), replyOp: 'r1', solutionId: null },
        }).commit(),
      );
    });

    it('nega zerar solutionId junto com -1 quando a resposta excluída NÃO é a solução (r2)', async () => {
      await assertFails(
        deleteReplyBatch(as(carol), 'r2', 'q1', {
          update: { replyCount: increment(-1), replyOp: 'r2', solutionId: null },
        }).commit(),
      );
    });

    it('nega remover a solução via lote sem excluir a resposta', async () => {
      const db = as(bob);
      const b = writeBatch(db);
      b.update(doc(db, 'posts/q1'), { replyCount: increment(-1), replyOp: 'r1', solutionId: null });
      await assertFails(b.commit());
    });
  });
});

// =============================================================================================
// 8. reports
// =============================================================================================
describe('8. reports', () => {
  const report = (over = {}) => ({
    postId: 'q1', reporterId: 'carol', reason: 'Spam', createdAt: serverTimestamp(), ...over,
  });

  it('permite denunciar com reporterId próprio', async () => {
    await assertSucceeds(setDoc(doc(as(carol), 'reports/rp1'), report()));
  });

  it('nega denúncia com reporterId de outro usuário', async () => {
    await assertFails(setDoc(doc(as(carol), 'reports/rp1'), report({ reporterId: 'bob' })));
  });

  it('nega denúncia sem e-mail verificado', async () => {
    await assertFails(setDoc(doc(as(carol, { verified: false }), 'reports/rp1'), report()));
  });

  it('nega denúncia com campo extra, motivo vazio ou acima de 300, createdAt do cliente', async () => {
    await assertFails(setDoc(doc(as(carol), 'reports/rp1'), report({ status: 'resolved' })));
    await assertFails(setDoc(doc(as(carol), 'reports/rp1'), report({ reason: '' })));
    await assertFails(setDoc(doc(as(carol), 'reports/rp1'), report({ reason: 'x'.repeat(301) })));
    await assertFails(setDoc(doc(as(carol), 'reports/rp1'), report({ createdAt: Timestamp.now() })));
  });

  it('nega ler denúncias (get e list), inclusive a própria', async () => {
    await adminSet('reports/rp1', { postId: 'q1', reporterId: 'carol', reason: 'Spam', createdAt: Timestamp.now() });
    await assertFails(getDoc(doc(as(carol), 'reports/rp1')));
    await assertFails(getDocs(collection(as(carol), 'reports')));
  });

  it('nega alterar e excluir denúncia', async () => {
    await adminSet('reports/rp1', { postId: 'q1', reporterId: 'carol', reason: 'Spam', createdAt: Timestamp.now() });
    await assertFails(updateDoc(doc(as(carol), 'reports/rp1'), { reason: 'outra' }));
    await assertFails(deleteDoc(doc(as(carol), 'reports/rp1')));
  });
});

// =============================================================================================
// 9. collection group "likes" (posts que eu marquei como úteis)
// =============================================================================================
describe('9. collection group likes', () => {
  beforeEach(async () => {
    await adminSet('posts/q1/likes/carol', { uid: 'carol', createdAt: Timestamp.now() });
    await adminSet('posts/q2/likes/carol', { uid: 'carol', createdAt: Timestamp.now() });
    await adminSet('posts/q1/likes/bob', { uid: 'bob', createdAt: Timestamp.now() });
  });

  it('permite listar os próprios likes (where uid == auth.uid), como likedIds do app', async () => {
    const snap = await assertSucceeds(getDocs(query(collectionGroup(as(carol), 'likes'), where('uid', '==', 'carol'))));
    expect(snap.docs.map((d) => d.ref.parent.parent.id).sort()).toEqual(['q1', 'q2']);
  });

  it('nega listar os likes de outro usuário', async () => {
    await assertFails(getDocs(query(collectionGroup(as(bob), 'likes'), where('uid', '==', 'carol'))));
  });

  it('nega listar todos os likes sem filtro', async () => {
    await assertFails(getDocs(collectionGroup(as(carol), 'likes')));
  });

  it('nega listar os próprios likes sem e-mail verificado', async () => {
    await assertFails(getDocs(query(collectionGroup(as(carol, { verified: false }), 'likes'), where('uid', '==', 'carol'))));
  });

  it('permite ler (get) o próprio like e nega o de outro uid', async () => {
    await assertSucceeds(getDoc(doc(as(carol), 'posts/q1/likes/carol')));
    await assertFails(getDoc(doc(as(bob), 'posts/q1/likes/carol')));
  });

  it('nega listar a subcoleção de likes de um post sem filtro (revelaria quem curtiu)', async () => {
    await assertFails(getDocs(collection(as(carol), 'posts/q1/likes')));
  });
});

// =============================================================================================
// 10. Achados extras (cenários de abuso além da cobertura mínima)
// =============================================================================================
describe('10. abuso extra', () => {
  // Corrigido (SEC-NOTIF-DUP): id determinístico por evento (REPLY_<resposta>, LIKE_<post>_<uid>,
  // SOLUTION_<resposta>), então só cabe uma notificação por evento.
  it('nega duas notificações REPLY para a mesma resposta no mesmo lote (spam amplificado)', async () => {
    const db = as(carol);
    const b = replyBatch(db, carol);
    b.set(
      doc(db, 'users/alice/notifications/ny'),
      notifData('REPLY', carol, 'r9', 'q1', 'Minha resposta'),
    );
    await assertFails(b.commit());
  });

  // Corrigido (SEC-NOTIF-DUP), variante LIKE.
  it('nega duas notificações LIKE para o mesmo like na mesma transação (spam amplificado)', async () => {
    const db = as(carol);
    await assertFails(
      runTransaction(db, async (tx) => {
        const post = (await tx.get(doc(db, 'posts/q1'))).data();
        await tx.get(doc(db, 'posts/q1/likes/carol'));
        tx.set(doc(db, 'posts/q1/likes/carol'), { uid: 'carol', createdAt: serverTimestamp() });
        tx.update(doc(db, 'posts/q1'), { likeCount: increment(1) });
        tx.set(doc(db, 'users/alice/notifications/LIKE_q1_carol'), notifData('LIKE', carol, 'q1', 'q1', post.text));
        tx.set(doc(db, 'users/alice/notifications/ny'), notifData('LIKE', carol, 'q1', 'q1', post.text));
      }),
    );
  });

  // Corrigido (SEC-SOL-DANGLING): o -1 de replyCountChange exige resource.data.solutionId != replyOp;
  // excluir a solução só pelo caminho solutionReplyRemoved (que zera solutionId).
  it('nega excluir a resposta-solução sem zerar solutionId (solutionId pendente)', async () => {
    await adminUpdate('posts/q1', { solutionId: 'r1' });
    const db = as(bob);
    const b = writeBatch(db);
    b.delete(doc(db, 'posts/r1'));
    b.update(doc(db, 'posts/q1'), { replyCount: increment(-1), replyOp: 'r1' });
    await assertFails(b.commit());
  });

  it('nega a pergunta apontando para outra raiz (parentId null mas rootId de outro post)', async () => {
    await assertFails(setDoc(doc(as(carol), 'posts/qz'), newPost(carol, 'x', 'ti', null, 'q1')));
  });

  it('nega editar likeCount para valor absoluto arbitrário', async () => {
    await assertFails(updateDoc(doc(as(carol), 'posts/q1'), { likeCount: 999 }));
  });

  it('nega alterar authorId de um post', async () => {
    await assertFails(updateDoc(doc(as(carol), 'posts/r1'), { authorId: 'carol' }));
  });

  it('nega escrever em coleção desconhecida', async () => {
    await assertFails(setDoc(doc(as(carol), 'admin/config'), { x: 1 }));
    await assertFails(getDoc(doc(as(carol), 'admin/config')));
  });
});

// =============================================================================================
// 11. Ids determinísticos de notificação e desfazer o evento (descurtir, desmarcar/trocar solução)
// =============================================================================================
describe('11. ids determinísticos e desfazer evento', () => {
  const nlike = (db, to, postId, from) => doc(db, 'users', to, 'notifications', `LIKE_${postId}_${from}`);
  const nsol = (db, to, replyId) => doc(db, 'users', to, 'notifications', `SOLUTION_${replyId}`);

  /** toggleLike (descurtir) como o app: like apagado + likeCount-1 + notificação LIKE do remetente apagada. */
  const unlikeTx = (db, me, postId, o = {}) =>
    runTransaction(db, async (tx) => {
      const postRef = doc(db, 'posts', postId);
      const likeRef = doc(db, 'posts', postId, 'likes', me.uid);
      const post = (await tx.get(postRef)).data();
      await tx.get(likeRef);
      if (o.del !== false) tx.delete(likeRef);
      if (o.count !== false) tx.update(postRef, { likeCount: increment(-1) });
      if (o.notif !== false) tx.delete(nlike(db, post.authorId, postId, me.uid));
    });

  /** setSolution como o app: troca solutionId, apaga a SOLUTION da anterior e cria a da nova. */
  function setSolutionBatch(db, me, o) {
    const b = writeBatch(db);
    b.update(doc(db, 'posts/q1'), { solutionId: o.to });
    if (o.oldAuthor) b.delete(nsol(db, o.oldAuthor, o.from));
    if (o.to && o.newAuthor) b.set(nsol(db, o.newAuthor, o.to), notifData('SOLUTION', me, o.to, 'q1', o.newText));
    return b;
  }

  describe('REPLY', () => {
    it('nega REPLY com id fora do padrão (ex.: auto-id)', async () => {
      await assertFails(replyBatch(as(carol), carol, { notifId: 'qualquer' }).commit());
    });

    it('nega REPLY com id de OUTRA resposta', async () => {
      await assertFails(replyBatch(as(carol), carol, { notifId: 'REPLY_r1' }).commit());
    });
  });

  describe('LIKE', () => {
    it('nega LIKE com id de outro remetente', async () => {
      await assertFails(likeTx(as(carol), carol, 'q1', { notifId: 'LIKE_q1_bob' }));
    });

    it('permite curtir → descurtir → curtir de novo (o descurtir apaga a notificação no mesmo lote)', async () => {
      await assertSucceeds(likeTx(as(carol), carol, 'q1'));
      await assertSucceeds(unlikeTx(as(carol), carol, 'q1'));
      await admin(async (db) => {
        expect((await getDoc(nlike(db, 'alice', 'q1', 'carol'))).exists()).toBe(false);
      });
      await assertSucceeds(likeTx(as(carol), carol, 'q1'));
      await admin(async (db) => {
        expect((await getDoc(doc(db, 'posts/q1'))).data().likeCount).toBe(1);
        expect((await getDoc(nlike(db, 'alice', 'q1', 'carol'))).exists()).toBe(true);
      });
    });

    it('permite descurtir depois de o destinatário ter apagado a notificação (delete de doc inexistente)', async () => {
      await assertSucceeds(likeTx(as(carol), carol, 'q1'));
      await assertSucceeds(deleteDoc(nlike(as(alice), 'alice', 'q1', 'carol')));
      await assertSucceeds(unlikeTx(as(carol), carol, 'q1'));
    });

    it('nega curtir de novo se a notificação antiga não foi apagada ao descurtir (não sobrescreve)', async () => {
      await assertSucceeds(likeTx(as(carol), carol, 'q1'));
      await assertSucceeds(unlikeTx(as(carol), carol, 'q1', { notif: false }));
      await assertFails(likeTx(as(carol), carol, 'q1'));
    });

    it('nega o remetente apagar a própria LIKE sem descurtir', async () => {
      await assertSucceeds(likeTx(as(carol), carol, 'q1'));
      await assertFails(deleteDoc(nlike(as(carol), 'alice', 'q1', 'carol')));
    });

    it('nega terceiro apagar notificação alheia (REPLY do bob na caixa da alice; LIKE da carol)', async () => {
      await assertFails(deleteDoc(doc(as(carol), 'users/alice/notifications/n1')));
      await assertFails(deleteDoc(doc(as(bob), 'users/alice/notifications/n1'))); // remetente de REPLY também não
      await assertSucceeds(likeTx(as(carol), carol, 'q1'));
      await assertFails(deleteDoc(nlike(as(bob), 'alice', 'q1', 'carol')));
    });

    it('nega terceiro apagar a LIKE alheia mesmo descurtindo o próprio like no mesmo lote', async () => {
      await assertSucceeds(likeTx(as(carol), carol, 'q1'));
      await assertSucceeds(likeTx(as(bob), bob, 'q1'));
      const db = as(bob);
      await assertFails(
        runTransaction(db, async (tx) => {
          await tx.get(doc(db, 'posts/q1'));
          await tx.get(doc(db, 'posts/q1/likes/bob'));
          tx.delete(doc(db, 'posts/q1/likes/bob'));
          tx.update(doc(db, 'posts/q1'), { likeCount: increment(-1) });
          tx.delete(nlike(db, 'alice', 'q1', 'carol'));
        }),
      );
    });

    it('permite apagar doc de notificação inexistente (no-op, nada a proteger)', async () => {
      await assertSucceeds(deleteDoc(doc(as(carol), 'users/alice/notifications/nao-existe')));
    });
  });

  describe('SOLUTION', () => {
    it('permite marcar → desmarcar → marcar a mesma solução', async () => {
      await assertSucceeds(setSolutionBatch(as(alice), alice, { to: 'r1', newAuthor: 'bob', newText: TEXT_R1 }).commit());
      await assertSucceeds(setSolutionBatch(as(alice), alice, { from: 'r1', to: null, oldAuthor: 'bob' }).commit());
      await admin(async (db) => {
        expect((await getDoc(nsol(db, 'bob', 'r1'))).exists()).toBe(false);
      });
      await assertSucceeds(setSolutionBatch(as(alice), alice, { to: 'r1', newAuthor: 'bob', newText: TEXT_R1 }).commit());
    });

    it('permite trocar a solução r1 → r2 (apaga a do bob e cria a da carol no mesmo lote)', async () => {
      await assertSucceeds(setSolutionBatch(as(alice), alice, { to: 'r1', newAuthor: 'bob', newText: TEXT_R1 }).commit());
      await assertSucceeds(
        setSolutionBatch(as(alice), alice, { from: 'r1', to: 'r2', oldAuthor: 'bob', newAuthor: 'carol', newText: TEXT_R2 }).commit(),
      );
      await admin(async (db) => {
        expect((await getDoc(nsol(db, 'bob', 'r1'))).exists()).toBe(false);
        expect((await getDoc(nsol(db, 'carol', 'r2'))).exists()).toBe(true);
        expect((await getDoc(doc(db, 'posts/q1'))).data().solutionId).toBe('r2');
      });
    });

    it('permite trocar a solução depois de o destinatário ter apagado a notificação', async () => {
      await assertSucceeds(setSolutionBatch(as(alice), alice, { to: 'r1', newAuthor: 'bob', newText: TEXT_R1 }).commit());
      await assertSucceeds(deleteDoc(nsol(as(bob), 'bob', 'r1')));
      await assertSucceeds(
        setSolutionBatch(as(alice), alice, { from: 'r1', to: 'r2', oldAuthor: 'bob', newAuthor: 'carol', newText: TEXT_R2 }).commit(),
      );
    });

    it('nega marcar de novo sem ter apagado a SOLUTION anterior (não sobrescreve)', async () => {
      await assertSucceeds(setSolutionBatch(as(alice), alice, { to: 'r1', newAuthor: 'bob', newText: TEXT_R1 }).commit());
      await assertSucceeds(updateDoc(doc(as(alice), 'posts/q1'), { solutionId: null }));
      await assertFails(setSolutionBatch(as(alice), alice, { to: 'r1', newAuthor: 'bob', newText: TEXT_R1 }).commit());
    });

    it('nega o autor da pergunta apagar a SOLUTION sem mudar a solução', async () => {
      await assertSucceeds(setSolutionBatch(as(alice), alice, { to: 'r1', newAuthor: 'bob', newText: TEXT_R1 }).commit());
      await assertFails(deleteDoc(nsol(as(alice), 'bob', 'r1')));
    });

    it('nega SOLUTION duplicada com outro id no mesmo lote', async () => {
      const db = as(alice);
      const b = setSolutionBatch(db, alice, { to: 'r1', newAuthor: 'bob', newText: TEXT_R1 });
      b.set(doc(db, 'users/bob/notifications/ny'), notifData('SOLUTION', alice, 'r1', 'q1', TEXT_R1));
      await assertFails(b.commit());
    });
  });

  describe('orçamento de get/exists nos lotes mais caros', () => {
    it('lote de resposta com notificação (resposta + replyCount/replyOp + REPLY) passa', async () => {
      await assertSucceeds(replyBatch(as(carol), carol).commit());
    });

    it('descurtir com exclusão da notificação existente passa', async () => {
      await assertSucceeds(likeTx(as(carol), carol, 'q1'));
      await assertSucceeds(unlikeTx(as(carol), carol, 'q1'));
    });

    it('trocar a solução apagando uma notificação e criando outra passa', async () => {
      await assertSucceeds(setSolutionBatch(as(alice), alice, { to: 'r1', newAuthor: 'bob', newText: TEXT_R1 }).commit());
      await assertSucceeds(
        setSolutionBatch(as(alice), alice, { from: 'r1', to: 'r2', oldAuthor: 'bob', newAuthor: 'carol', newText: TEXT_R2 }).commit(),
      );
    });

    it('excluir a resposta-solução (delete + replyCount/replyOp/solutionId) passa', async () => {
      await adminUpdate('posts/q1', { solutionId: 'r1' });
      const db = as(bob);
      const b = writeBatch(db);
      b.delete(doc(db, 'posts/r1'));
      b.update(doc(db, 'posts/q1'), { replyCount: increment(-1), replyOp: 'r1', solutionId: null });
      await assertSucceeds(b.commit());
    });
  });
});

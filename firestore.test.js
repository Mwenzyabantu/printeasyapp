const test = require('node:test');
const fs = require('node:fs');
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require('@firebase/rules-unit-testing');
const {
  doc,
  setDoc,
  getDoc,
  getDocs,
  updateDoc,
  deleteDoc,
  collection,
  serverTimestamp,
} = require('firebase/firestore');

const PROJECT_ID = 'gen-lang-client-0139158060';

let testEnv;

test.before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules: fs.readFileSync('firestore.rules', 'utf8'),
      host: '127.0.0.1',
      port: 8085,
    },
  });
});

test.beforeEach(async () => {
  await testEnv.clearFirestore();
});

test.after(async () => {
  if (testEnv) await testEnv.cleanup();
});

function validShop(overrides = {}) {
  return {
    name: 'Copperbelt Print Hub',
    ownerName: 'Chanda Mulenga',
    description: 'Fast A4, thesis binding, and lamination.',
    location: 'Jumbo Drive, Kitwe, Zambia',
    shopCode: 'CP1024',
    status: 'active',
    email: 'shop@example.com',
    phone: '+260977000111',
    whatsapp: '+260977000111',
    mtnNumber: '0966000111',
    airtelNumber: '0977000111',
    zamtelNumber: '',
    acceptsCash: true,
    acceptsMtn: true,
    acceptsAirtel: true,
    acceptsZamtel: false,
    openingHours: 'Mon-Fri 08:00-12:00, 13:00-17:00',
    operatingHoursJson: '{}',
    capabilitiesJson: '[]',
    customCapabilitiesJson: '[]',
    latitude: -12.8024,
    longitude: 28.2132,
    onboardingCompleted: true,
    priceBw: 1.5,
    priceColor: 5.0,
    staplePrice: 2.0,
    bindingPrice: 15.0,
    laminationPrice: 10.0,
    holePunchPrice: 1.0,
    deliveryAvailable: true,
    deliveryFlatRateEnabled: false,
    deliveryFlatFee: 20.0,
    deliveryBaseFee: 15.0,
    deliveryBaseKm: 2.0,
    deliveryExtraPerKm: 5.0,
    deliveryFreeAbove: 200.0,
    rushStandard: 1.0,
    rushExpress: 1.5,
    rushUrgent: 2.0,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

test('owner can create, read, update, list, and delete their shop profile', async () => {
  const aliceDb = testEnv.authenticatedContext('alice').firestore();
  const shopRef = doc(aliceDb, 'users/alice/shops/shop_owner_primary');

  await assertSucceeds(setDoc(shopRef, validShop()));
  await assertSucceeds(getDoc(shopRef));
  await assertSucceeds(getDocs(collection(aliceDb, 'users/alice/shops')));
  await assertSucceeds(updateDoc(shopRef, { status: 'paused', updatedAt: serverTimestamp() }));
  await assertSucceeds(deleteDoc(shopRef));
});

test('unauthenticated user is denied access', async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const shopRef = doc(unauthDb, 'users/alice/shops/shop_owner_primary');

  await assertFails(getDoc(shopRef));
  await assertFails(setDoc(shopRef, validShop()));
});

test('cross-user read and write are denied', async () => {
  const aliceDb = testEnv.authenticatedContext('alice').firestore();
  const bobDb = testEnv.authenticatedContext('bob').firestore();

  await assertSucceeds(setDoc(doc(aliceDb, 'users/alice/shops/shop_owner_primary'), validShop()));
  await assertFails(getDoc(doc(bobDb, 'users/alice/shops/shop_owner_primary')));
  await assertFails(updateDoc(doc(bobDb, 'users/alice/shops/shop_owner_primary'), { name: 'Hacked', updatedAt: serverTimestamp() }));
  await assertFails(deleteDoc(doc(bobDb, 'users/alice/shops/shop_owner_primary')));
});

test('invalid shop status (busy) and unexpected fields are rejected', async () => {
  const aliceDb = testEnv.authenticatedContext('alice').firestore();
  await assertFails(setDoc(doc(aliceDb, 'users/alice/shops/bad1'), validShop({ status: 'busy' })));
  await assertFails(setDoc(doc(aliceDb, 'users/alice/shops/bad2'), validShop({ extraField: 'nope' })));
  await assertFails(setDoc(doc(aliceDb, 'users/alice/shops/bad3'), validShop({ name: '' })));
});

test('owner can create and read orders, expenses, and cashSales', async () => {
  const aliceDb = testEnv.authenticatedContext('alice').firestore();

  await assertSucceeds(setDoc(doc(aliceDb, 'users/alice/orders/PE-1234-AAA'), {
    shopId: 'shop_owner_primary',
    customerName: 'Chisomo',
    source: 'lan',
    status: 'printing',
    fileName: 'thesis.pdf',
    totalPages: 12,
    colorPages: 2,
    bwPages: 10,
    copies: 1,
    finishingSummary: 'Binding',
    deliveryMethod: 'in_shop',
    deliveryAddress: 'In-Shop Counter',
    total: 40.0,
    shopPayout: 36.8,
    pickupCode: '1234',
    folderTag: 'Folder A',
    paymentMethod: 'cash',
    paymentStatus: 'unpaid',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  }));

  await assertSucceeds(setDoc(doc(aliceDb, 'users/alice/expenses/exp_1'), {
    localId: 1,
    title: 'A4 Paper Box',
    category: 'paper',
    amount: 320.0,
    paymentMethod: 'cash',
    note: '5 reams',
    recordedAtMillis: Date.now(),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  }));

  await assertSucceeds(setDoc(doc(aliceDb, 'users/alice/cashSales/sale_1'), {
    localId: 1,
    description: 'Walk-in photocopy',
    pages: 10,
    amount: 15.0,
    paymentMethod: 'cash',
    recordedAtMillis: Date.now(),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  }));

  await assertSucceeds(getDocs(collection(aliceDb, 'users/alice/orders')));
  await assertSucceeds(getDocs(collection(aliceDb, 'users/alice/expenses')));
  await assertSucceeds(getDocs(collection(aliceDb, 'users/alice/cashSales')));
});

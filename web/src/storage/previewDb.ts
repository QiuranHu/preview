import { BookMeta, InkStroke, StoredBook } from './types';

const DB_NAME = 'preview_web_library_v1';
const DB_VERSION = 1;
const STORE_BOOKS = 'books';

function openDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const req = indexedDB.open(DB_NAME, DB_VERSION);
    req.onupgradeneeded = () => {
      const db = req.result;
      if (!db.objectStoreNames.contains(STORE_BOOKS)) {
        db.createObjectStore(STORE_BOOKS, { keyPath: 'id' });
      }
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
}

function stripBinary(book: StoredBook): BookMeta {
  const { pdfData: _ignored, ...meta } = book;
  return meta;
}

export async function listAllBooks(): Promise<BookMeta[]> {
  const db = await openDb();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_BOOKS, 'readonly');
    const store = tx.objectStore(STORE_BOOKS);
    const req = store.getAll();
    req.onsuccess = () => {
      const rows = (req.result as StoredBook[]).map(stripBinary);
      rows.sort((a, b) => b.lastOpenedAt - a.lastOpenedAt);
      resolve(rows);
    };
    req.onerror = () => reject(req.error);
  });
}

export async function getStoredBook(id: string): Promise<StoredBook | null> {
  const db = await openDb();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_BOOKS, 'readonly');
    const req = tx.objectStore(STORE_BOOKS).get(id);
    req.onsuccess = () => resolve((req.result as StoredBook | undefined) ?? null);
    req.onerror = () => reject(req.error);
  });
}

export async function saveBook(book: StoredBook): Promise<void> {
  const db = await openDb();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_BOOKS, 'readwrite');
    tx.objectStore(STORE_BOOKS).put(book);
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
  });
}

export async function updateBookProgress(
  id: string,
  patch: Partial<Pick<BookMeta, 'lastPageNumber' | 'lastOpenedAt' | 'bookmarks' | 'strokes' | 'title' | 'coverDataUrl' | 'pageCount'>>,
): Promise<BookMeta | null> {
  const existing = await getStoredBook(id);
  if (!existing) return null;
  const updated: StoredBook = { ...existing, ...patch };
  await saveBook(updated);
  return stripBinary(updated);
}

export async function updateBookStrokes(id: string, strokes: InkStroke[]): Promise<BookMeta | null> {
  return updateBookProgress(id, { strokes });
}

export async function deleteBookById(id: string): Promise<void> {
  const db = await openDb();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_BOOKS, 'readwrite');
    tx.objectStore(STORE_BOOKS).delete(id);
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
  });
}

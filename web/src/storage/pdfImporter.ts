import * as pdfjsLib from 'pdfjs-dist';
import pdfWorkerUrl from 'pdfjs-dist/build/pdf.worker.min.mjs?url';
import { BookMeta, StoredBook } from './types';
import { saveBook } from './previewDb';

pdfjsLib.GlobalWorkerOptions.workerSrc = pdfWorkerUrl;

export { pdfjsLib };

export async function importPdfFile(file: File): Promise<BookMeta> {
  const arrayBuffer = await file.arrayBuffer();
  // Clone a copy for PDF.js because transferring ArrayBuffer to worker detaches it
  const parseBytes = new Uint8Array(arrayBuffer.slice(0));
  const loadingTask = pdfjsLib.getDocument({ data: parseBytes });
  const pdfDoc = await loadingTask.promise;

  let coverDataUrl: string | undefined;
  try {
    if (pdfDoc.numPages > 0) {
      const page = await pdfDoc.getPage(1);
      const baseViewport = page.getViewport({ scale: 1 });
      const targetWidth = 360;
      const scale = Math.min(2, targetWidth / Math.max(1, baseViewport.width));
      const viewport = page.getViewport({ scale });
      const canvas = document.createElement('canvas');
      canvas.width = Math.round(viewport.width);
      canvas.height = Math.round(viewport.height);
      const ctx = canvas.getContext('2d');
      if (ctx) {
        ctx.fillStyle = '#FFFFFF';
        ctx.fillRect(0, 0, canvas.width, canvas.height);
        await page.render({ canvasContext: ctx, viewport }).promise;
        coverDataUrl = canvas.toDataURL('image/jpeg', 0.85);
      }
      page.cleanup();
    }
  } catch {
    // Fallback gracefully without cover thumbnail
  }

  const pageCount = pdfDoc.numPages;
  await pdfDoc.destroy();

  const now = Date.now();
  const title = file.name.replace(/\.pdf$/i, '') || 'Untitled';
  const id = `pdf_${now}_${Math.random().toString(36).slice(2, 8)}`;

  const stored: StoredBook = {
    id,
    title,
    fileName: file.name,
    fileSizeBytes: file.size,
    pageCount,
    lastPageNumber: 1,
    lastOpenedAt: now,
    addedAt: now,
    coverDataUrl,
    bookmarks: [],
    strokes: [],
    pdfData: arrayBuffer,
  };

  await saveBook(stored);
  const { pdfData: _ignored, ...meta } = stored;
  return meta;
}

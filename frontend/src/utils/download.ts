import { localStg } from '@/utils/storage';

/**
 * Download a file with the JWT Authorization header.
 */
export async function downloadFile(url: string, filename: string) {
  const token = localStg.get('token');
  const response = await fetch(url, {
    headers: token ? { Authorization: `Bearer ${token}` } : {}
  });
  if (!response.ok) {
    throw new Error(`download failed: ${response.status}`);
  }
  await saveBlob(await response.blob(), filename);
}

/** POST a JSON body and save the binary response (server-side PDF). */
export async function downloadPostFile(url: string, body: unknown, filename: string) {
  const token = localStg.get('token');
  const response = await fetch(url, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {})
    },
    body: JSON.stringify(body)
  });
  if (!response.ok) {
    throw new Error(`download failed: ${response.status}`);
  }
  await saveBlob(await response.blob(), filename);
}

async function saveBlob(blob: Blob, filename: string) {
  const objectUrl = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = objectUrl;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  link.remove();
  URL.revokeObjectURL(objectUrl);
}

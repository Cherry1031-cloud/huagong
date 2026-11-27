import { cpSync, existsSync, mkdirSync, rmSync } from 'node:fs';
import { resolve } from 'node:path';

const root = resolve(import.meta.dirname, '..');
const source = resolve(root, '../frontend/dist');
const target = resolve(root, 'www');

if (!existsSync(source)) {
  console.error('frontend/dist not found; run `pnpm build` in frontend first');
  process.exit(1);
}

rmSync(target, { recursive: true, force: true });
mkdirSync(target, { recursive: true });
cpSync(source, target, { recursive: true });
console.log(`copied ${source} -> ${target}`);

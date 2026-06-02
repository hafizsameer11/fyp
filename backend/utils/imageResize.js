const sharp = require('sharp');

const DEFAULT_MAX = 1600;
const JPEG_QUALITY = 90;

/**
 * Resize buffer so longest edge <= maxDimension, convert to JPEG.
 * @param {Buffer} inputBuffer
 * @param {{ maxDimension?: number }} opts
 * @returns {Promise<{ buffer: Buffer, mime: string }>}
 */
async function resizeToJpeg(inputBuffer, opts = {}) {
  const maxDimension = opts.maxDimension ?? DEFAULT_MAX;
  const img = sharp(inputBuffer);
  const meta = await img.metadata();
  const w = meta.width || maxDimension;
  const h = meta.height || maxDimension;
  const longest = Math.max(w, h);
  let pipeline = img.rotate();
  if (longest > maxDimension) {
    pipeline = pipeline.resize({
      width: w >= h ? maxDimension : undefined,
      height: h > w ? maxDimension : undefined,
      fit: 'inside',
      withoutEnlargement: true,
    });
  }
  const buffer = await pipeline.jpeg({ quality: JPEG_QUALITY }).toBuffer();
  return { buffer, mime: 'image/jpeg' };
}

module.exports = { resizeToJpeg, DEFAULT_MAX, JPEG_QUALITY };

// A stack count as the game draws it: white digits of the default font (6 pixels apart) with a dark shadow.
export function drawCount(font, n) {
  const text = String(n)
  const width = text.length * 6
  const height = 8
  const pixels = Buffer.alloc(width * height * 4)
  for (const [offset, color] of [[1, 0x3f], [0, 0xff]]) {
    ;[...text].forEach((digit, i) => {
      for (let y = 0; y < 7; y++) {
        for (let x = 0; x < 5; x++) {
          if (!font.pixels[((24 + y) * font.width + Number(digit) * 8 + x) * 4 + 3]) continue
          pixels.fill(color, ((y + offset) * width + i * 6 + x + offset) * 4, ((y + offset) * width + i * 6 + x + offset) * 4 + 3)
          pixels[((y + offset) * width + i * 6 + x + offset) * 4 + 3] = 255
        }
      }
    })
  }
  return { width, height, pixels }
}

export const namePattern = /^[^\p{Z}\p{Cc}](?:[^\p{Cc}\p{Zl}\p{Zp}]*[^\p{Z}\p{Cc}])?$/u
export const contentCharacter = /[^\p{Z}\p{Cc}\p{Cf}]/u

export function nameLength(value: string) {
  return Array.from(value.trim()).length
}

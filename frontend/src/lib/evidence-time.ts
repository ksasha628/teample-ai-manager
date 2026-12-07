import type { TranscriptSegment } from "../types/transcription";

/** Match the complete quote; short acknowledgements must not match every quote. */
export function findEvidenceStart(quote: string, segments: TranscriptSegment[]) {
  const normalize = (value: string) => value
    .replace(/^\[[0-9:]+\]\s*[^:]{0,20}:\s*/, "")
    .replace(/[\s"“”'‘’.,!?~…]/g, "").toLowerCase();
  const needle = normalize(quote);
  if (!needle) return null;
  // Old results with every utterance defaulted to zero have no usable timeline.
  if (segments.length > 1 && segments.every(segment => segment.startMs === 0)
      && !segments.some(segment => segment.words?.some(word => word.startMs > 0))) return null;
  const texts = segments.map(segment => normalize(segment.text));
  // Quotes can span adjacent utterances. Keep the first actual character's offset.
  const transcript = texts.join("");
  const offset = transcript.indexOf(needle);
  if (offset < 0) return null;
  let end = 0;
  for (let i = 0; i < segments.length; i++) {
    end += texts[i].length;
    if (offset < end) {
      const words = segments[i].words ?? [];
      // Only use word offsets when their text agrees with the stored utterance.
      if (words.length && normalize(words.map(word => word.text).join("")) === texts[i]) {
        const localOffset = offset - (end - texts[i].length);
        let wordEnd = 0;
        for (const word of words) {
          wordEnd += normalize(word.text).length;
          if (localOffset < wordEnd) {
            return Number.isFinite(word.startMs) && word.startMs >= 0 ? word.startMs : null;
          }
        }
      }
      if (segments.length === 1 && offset > 0 && segments[i].startMs === 0) return null;
      const start = segments[i].startMs;
      return typeof start === "number" && Number.isFinite(start) && start >= 0 ? start : null;
    }
  }
  return null;
}

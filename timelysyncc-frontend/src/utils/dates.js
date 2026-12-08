// Formats a date for an <input type="datetime-local">, which expects the
// user's LOCAL time. (toISOString() would give UTC and shift the time by the
// user's offset, for example 5h30 in India, every time a task is edited.)
export const toDatetimeLocalValue = (isoString) => {
  const date = new Date(isoString);
  if (Number.isNaN(date.getTime())) return "";
  const pad = (n) => String(n).padStart(2, "0");
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
};

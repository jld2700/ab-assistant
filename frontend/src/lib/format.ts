export function fmtTime(ms?: number): string {
  if (!ms) return "";
  try {
    return new Date(ms).toISOString();
  } catch {
    return String(ms);
  }
}

export function clsx(...parts: Array<string | false | null | undefined>): string {
  return parts.filter(Boolean).join(" ");
}

export function pretty(obj: unknown): string {
  try {
    return JSON.stringify(obj, null, 2);
  } catch {
    return String(obj);
  }
}

/**
 * Smart JSON formatter that avoids double-escaping of special characters
 * This prevents strings like "\n" from being displayed as literal "\n" instead of newlines
 */
export function smartFormat(obj: unknown, indent = 0): string {
  const indentStr = '  '.repeat(indent);

  // Handle null/undefined
  if (obj === null) return 'null';
  if (obj === undefined) return 'undefined';

  // Handle strings - return as-is without re-escaping
  if (typeof obj === 'string') {
    return obj;
  }

  // Handle primitives
  if (typeof obj === 'number') return String(obj);
  if (typeof obj === 'boolean') return String(obj);

  // Handle arrays
  if (Array.isArray(obj)) {
    if (obj.length === 0) return '[]';
    const items = obj.map(item => {
      const formatted = smartFormat(item, indent + 1);
      // For multi-line values, add proper indentation
      if (formatted.includes('\n') && typeof item === 'object') {
        return '\n' + '  '.repeat(indent + 1) + formatted;
      }
      return formatted;
    });
    // Check if any item is multi-line
    const isMultiLine = items.some(item => item.includes('\n'));
    if (isMultiLine) {
      return '[\n' + items.map((item, i) => {
        const indented = '  '.repeat(indent + 1) + item;
        return i < items.length - 1 ? indented + ',' : indented;
      }).join('\n') + '\n' + indentStr + ']';
    }
    return '[' + items.join(', ') + ']';
  }

  // Handle objects
  if (typeof obj === 'object') {
    const keys = Object.keys(obj);
    if (keys.length === 0) return '{}';

    const entries = keys.map(key => {
      const value = (obj as any)[key];
      const formattedValue = smartFormat(value, indent + 1);

      // For multi-line values, format properly
      if (formattedValue.includes('\n') && typeof value === 'object' && value !== null) {
        return '\n' + '  '.repeat(indent + 1) + JSON.stringify(key) + ': ' + formattedValue;
      }

      return JSON.stringify(key) + ': ' + formattedValue;
    });

    // Check if any entry is multi-line
    const isMultiLine = entries.some(entry => entry.includes('\n'));
    if (isMultiLine) {
      return '{\n' + entries.map((entry, i) => {
        // Handle entries that start with newline (nested objects/arrays)
        const entryContent = entry.startsWith('\n') ? entry.substring(1) : entry;
        const indentedEntry = '  '.repeat(indent + 1) + entryContent;
        return i < entries.length - 1 ? indentedEntry + ',' : indentedEntry;
      }).join('\n') + '\n' + indentStr + '}';
    }

    return '{ ' + entries.join(', ') + ' }';
  }

  return String(obj);
}

/**
 * Format event for display using smart formatting
 * This avoids double-escaping of special characters in LLM prompts and responses
 */
export function prettyEvent(obj: unknown): string {
  try {
    return smartFormat(obj);
  } catch {
    return String(obj);
  }
}

/**
 * Check if a value contains multi-line content
 */
function isMultiLine(value: unknown): boolean {
  if (typeof value === 'string') {
    return value.includes('\n') || value.length > 80;
  }
  if (Array.isArray(value)) {
    return value.length > 3 || value.some(isMultiLine);
  }
  if (typeof value === 'object' && value !== null) {
    const keys = Object.keys(value);
    return keys.length > 3 || keys.some(key => isMultiLine((value as any)[key]));
  }
  return false;
}

/**
 * Smart JSON formatter that only expands multi-line content
 * Keeps simple values on the same line for better readability
 */
export function smartFormatCompact(obj: unknown, indent = 0): string {
  const indentStr = '  '.repeat(indent);

  if (obj === null) return 'null';
  if (obj === undefined) return 'undefined';

  if (typeof obj === 'string') {
    return obj;
  }

  if (typeof obj === 'number') return String(obj);
  if (typeof obj === 'boolean') return String(obj);

  if (Array.isArray(obj)) {
    if (obj.length === 0) return '[]';

    // If array contains simple/short values, keep on one line
    if (!isMultiLine(obj)) {
      const items = obj.map(item => smartFormatCompact(item, 0));
      return '[' + items.join(', ') + ']';
    }

    // Multi-line format for complex arrays
    const items = obj.map(item => {
      const formatted = smartFormatCompact(item, indent + 1);
      if (formatted.includes('\n')) {
        return '\n' + '  '.repeat(indent + 1) + formatted;
      }
      return '  '.repeat(indent + 1) + formatted;
    });
    return '[\n' + items.map((item, i) => i < items.length - 1 ? item + ',' : item).join('\n') + '\n' + indentStr + ']';
  }

  if (typeof obj === 'object') {
    const keys = Object.keys(obj);
    if (keys.length === 0) return '{}';

    // If object contains simple/short values, keep on one line
    if (!isMultiLine(obj)) {
      const entries = keys.map(key => {
        const value = (obj as any)[key];
        return JSON.stringify(key) + ': ' + smartFormatCompact(value, 0);
      });
      return '{ ' + entries.join(', ') + ' }';
    }

    // Multi-line format for complex objects
    const entries = keys.map(key => {
      const value = (obj as any)[key];
      const formattedValue = smartFormatCompact(value, indent + 1);

      if (formattedValue.includes('\n')) {
        return '\n' + '  '.repeat(indent + 1) + JSON.stringify(key) + ': ' + formattedValue;
      }

      return JSON.stringify(key) + ': ' + formattedValue;
    });

    return '{\n' + entries.map((entry, i) => {
      const entryContent = entry.startsWith('\n') ? entry.substring(1) : entry;
      const indentedEntry = '  '.repeat(indent + 1) + entryContent;
      return i < entries.length - 1 ? indentedEntry + ',' : indentedEntry;
    }).join('\n') + '\n' + indentStr + '}';
  }

  return String(obj);
}

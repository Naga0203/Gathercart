interface ApiErrorBody {
  message?: string;
  errors?: Array<{ field?: string; message?: string }>;
}

export function getApiErrorMessage(err: unknown, fallback: string): string {
  if (err && typeof err === 'object' && 'response' in err) {
    const data = (err as { response?: { data?: ApiErrorBody } }).response?.data;
    if (data?.errors && data.errors.length > 0) {
      const detail = data.errors
        .map((e) => e.message)
        .filter((m): m is string => Boolean(m && m.trim()))
        .join(' • ');
      if (detail) return detail;
    }
    if (data?.message) {
      return data.message;
    }
  }
  if (err instanceof Error && err.message) {
    return err.message;
  }
  return fallback;
}

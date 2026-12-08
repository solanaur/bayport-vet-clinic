/** HTTP-callable warm ping (scheduled keep-warm is not publicly invokable on Netlify). */
import { warmUpstream } from "./warm-shared.mjs";

export default async () => {
  const result = await warmUpstream();
  return new Response(JSON.stringify(result), {
    status: result.ok ? 200 : 503,
    headers: {
      "Content-Type": "application/json",
      "Cache-Control": "no-store",
      ...(result.ok ? {} : { "Retry-After": "3" }),
    },
  });
};

/** Scheduled ping so the free-tier API stays warm for login.
 *  Netlify returns HTTP 403 for public calls to scheduled functions — that is expected.
 *  Use /.netlify/functions/warm-api for a manual/HTTP-callable warm check.
 */
import { warmUpstream } from "./warm-shared.mjs";

export default async () => {
  const result = await warmUpstream();
  return new Response(JSON.stringify(result), {
    status: 200,
    headers: { "Content-Type": "application/json", "Cache-Control": "no-store" },
  });
};

export const config = {
  schedule: "*/14 * * * *",
};

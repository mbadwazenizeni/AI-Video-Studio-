// Suno callback sink. Suno requires a callBackUrl on every generation request
// and POSTs task-completion updates to it. The ai-jobs function polls
// record-info for results instead, so this endpoint just acknowledges with 200
// to prevent the task being marked CALLBACK_EXCEPTION. No auth (Suno posts here).
Deno.serve((_req: Request): Response => {
  return new Response(JSON.stringify({ code: 200, msg: "ok" }), {
    status: 200,
    headers: { "Content-Type": "application/json" },
  });
});

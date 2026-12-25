/**
 * Cloudflare Worker: Tiếp nhận & đối soát Webhook thanh toán VietQR từ SePay
 * - Xác thực Apikey bằng so sánh hằng thời gian (constant-time compare)
 * - Chống cộng trùng (idempotency) theo Document ID = payments/{txId}
 * - Ghi ngoại lệ UNDERPAID / UNMATCHED / LATE_PAYMENT vào payment_exceptions
 * - Cập nhật orders/{orderId}.status = "PAID" và đẩy thông báo FCM
 */

const ORDER_CODE_REGEX = /\bSL[A-Z0-9]{6,12}\b/i;

function constantTimeEqual(a, b) {
  const enc = new TextEncoder();
  const ab = enc.encode(String(a || ""));
  const bb = enc.encode(String(b || ""));
  if (ab.length !== bb.length) return false;
  let diff = 0;
  for (let i = 0; i < ab.length; i++) {
    diff |= ab[i] ^ bb[i];
  }
  return diff === 0;
}

function firestoreBaseUrl(env) {
  return `https://firestore.googleapis.com/v1/projects/${env.FIREBASE_PROJECT_ID}/databases/(default)/documents`;
}

function authHeaders(env) {
  return {
    "Authorization": `Bearer ${env.FIREBASE_SERVICE_TOKEN}`,
    "Content-Type": "application/json",
  };
}

function toFirestoreValue(val) {
  if (val === null || val === undefined) return { nullValue: null };
  if (typeof val === "boolean") return { booleanValue: val };
  if (typeof val === "number") {
    return Number.isInteger(val) ? { integerValue: String(val) } : { doubleValue: val };
  }
  return { stringValue: String(val) };
}

function toFirestoreFields(obj) {
  const fields = {};
  for (const [k, v] of Object.entries(obj)) {
    fields[k] = toFirestoreValue(v);
  }
  return { fields };
}

async function paymentExists(env, txId) {
  const res = await fetch(`${firestoreBaseUrl(env)}/payments/${encodeURIComponent(txId)}`, {
    method: "GET",
    headers: authHeaders(env),
  });
  return res.status === 200;
}

async function findOrderByPaymentCode(env, paymentCode) {
  const url = `${firestoreBaseUrl(env)}:runQuery`;
  const body = {
    structuredQuery: {
      from: [{ collectionId: "orders" }],
      where: {
        fieldFilter: {
          field: { fieldPath: "paymentCode" },
          op: "EQUAL",
          value: { stringValue: paymentCode },
        },
      },
      limit: 1,
    },
  };
  const res = await fetch(url, {
    method: "POST",
    headers: authHeaders(env),
    body: JSON.stringify(body),
  });
  if (!res.ok) {
    throw new Error(`Firestore query failed: ${res.status}`);
  }
  const rows = await res.json();
  const doc = rows?.[0]?.document;
  if (!doc) return null;

  const f = doc.fields || {};
  return {
    orderId: f.orderId?.stringValue || doc.name.split("/").pop(),
    userId: f.userId?.stringValue || "",
    status: f.status?.stringValue || "",
    expectedAmount: Number(f.expectedAmount?.integerValue || f.expectedAmount?.doubleValue || 0),
    holdExpiresAt: Number(f.holdExpiresAt?.integerValue || 0),
  };
}

async function logException(env, { txId, reason, rawContent, amount, referenceCode }) {
  const safeContent = String(rawContent || "").slice(0, 300);
  const excId = `EXC_${txId}_${Date.now()}`;
  const res = await fetch(`${firestoreBaseUrl(env)}/payment_exceptions/${encodeURIComponent(excId)}`, {
    method: "PATCH",
    headers: authHeaders(env),
    body: JSON.stringify(
      toFirestoreFields({
        excId,
        txId,
        reason,
        rawContent: safeContent,
        amount,
        referenceCode: String(referenceCode || ""),
        status: "OPEN",
        createdAt: Date.now(),
      })
    ),
  });
  if (!res.ok) {
    throw new Error(`Failed to log exception: ${res.status}`);
  }
}

async function commitPaidOrder(env, { txId, orderId, paymentCode, amount, content, referenceCode, gateway }) {
  const now = Date.now();
  // 1. Tạo document payments/{txId}
  const payRes = await fetch(`${firestoreBaseUrl(env)}/payments/${encodeURIComponent(txId)}`, {
    method: "PATCH",
    headers: authHeaders(env),
    body: JSON.stringify(
      toFirestoreFields({
        txId,
        orderId,
        paymentCode,
        transferAmount: amount,
        content: String(content || "").slice(0, 300),
        referenceCode: String(referenceCode || ""),
        gateway: String(gateway || ""),
        processedAt: now,
      })
    ),
  });
  if (!payRes.ok) {
    throw new Error(`Failed to save payment: ${payRes.status}`);
  }

  // 2. Cập nhật orders/{orderId}.status = "PAID"
  const orderUrl = `${firestoreBaseUrl(env)}/orders/${encodeURIComponent(orderId)}?updateMask.fieldPaths=status&updateMask.fieldPaths=paidAt`;
  const ordRes = await fetch(orderUrl, {
    method: "PATCH",
    headers: authHeaders(env),
    body: JSON.stringify(
      toFirestoreFields({
        status: "PAID",
        paidAt: now,
      })
    ),
  });
  if (!ordRes.ok) {
    throw new Error(`Failed to update order status: ${ordRes.status}`);
  }
}

async function sendFcmBestEffort(env, userId, title, body) {
  if (!env.FCM_SERVER_KEY || !userId) return;
  try {
    const userRes = await fetch(`${firestoreBaseUrl(env)}/users/${encodeURIComponent(userId)}`, {
      headers: authHeaders(env),
    });
    if (!userRes.ok) return;
    const userDoc = await userRes.json();
    const token = userDoc?.fields?.fcmToken?.stringValue;
    if (!token) return;

    await fetch("https://fcm.googleapis.com/fcm/send", {
      method: "POST",
      headers: {
        "Authorization": `key=${env.FCM_SERVER_KEY}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        to: token,
        notification: { title, body },
        data: { type: "PAYMENT_PAID" },
      }),
    });
  } catch {
    // Không chặn phản hồi webhook nếu thông báo đẩy lỗi tạm thời
  }
}

export default {
  async fetch(request, env) {
    if (request.method !== "POST") {
      return new Response("Method Not Allowed", { status: 405 });
    }

    const auth = request.headers.get("Authorization") || "";
    const expected = `Apikey ${env.SEPAY_WEBHOOK_KEY || ""}`;
    if (!env.SEPAY_WEBHOOK_KEY || !constantTimeEqual(auth, expected)) {
      return new Response("Unauthorized", { status: 401 });
    }

    let payload;
    try {
      payload = await request.json();
    } catch {
      return new Response("Invalid JSON", { status: 400 });
    }

    const txId = String(payload.id || "").trim();
    const transferType = String(payload.transferType || "").toLowerCase();
    const amount = Number(payload.transferAmount || 0);
    const content = String(payload.content || "");
    const referenceCode = String(payload.referenceCode || "");
    const gateway = String(payload.gateway || "");

    if (transferType !== "in" || !txId) {
      return Response.json({ ok: true, status: "IGNORED", txId });
    }

    try {
      if (await paymentExists(env, txId)) {
        return Response.json({ ok: true, status: "DUPLICATE", txId });
      }

      const match = content.match(ORDER_CODE_REGEX);
      if (!match) {
        await logException(env, { txId, reason: "UNMATCHED", rawContent: content, amount, referenceCode });
        return Response.json({ ok: true, status: "UNMATCHED", txId });
      }

      const paymentCode = match[0].toUpperCase();
      const order = await findOrderByPaymentCode(env, paymentCode);
      const graceWindowMs = 30000;

      if (!order || order.status !== "PENDING_PAYMENT" || (order.holdExpiresAt > 0 && Date.now() > order.holdExpiresAt + graceWindowMs)) {
        await logException(env, { txId, reason: "LATE_PAYMENT", rawContent: content, amount, referenceCode });
        return Response.json({ ok: true, status: "LATE_PAYMENT", txId });
      }

      if (amount < order.expectedAmount) {
        await logException(env, { txId, reason: "UNDERPAID", rawContent: content, amount, referenceCode });
        return Response.json({ ok: true, status: "UNDERPAID", txId });
      }

      await commitPaidOrder(env, {
        txId,
        orderId: order.orderId,
        paymentCode,
        amount,
        content,
        referenceCode,
        gateway,
      });

      await sendFcmBestEffort(
        env,
        order.userId,
        "Thanh toán thành công",
        `Đơn ${order.orderId} đã xác nhận. Bạn có thể mở ngăn tủ.`
      );

      return Response.json({ ok: true, status: "PAID", txId, orderId: order.orderId });
    } catch (err) {
      // Trả 503 để SePay tự retry khi lỗi kết nối Firebase tạm thời
      return Response.json({ ok: false, error: err.message }, { status: 503 });
    }
  },
};

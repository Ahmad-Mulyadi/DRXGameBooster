import fs from "node:fs/promises";

export class FirebaseBridge {
  constructor() {
    this.enabled = false;
    this.reason = "Firebase Admin SDK not configured.";
    this.app = null;
    this.firestore = null;
    this.messaging = null;
  }

  async init({ serviceAccountRaw, credentialsPath, projectId, databaseId } = {}) {
    let credentialObj = null;
    try {
      if (serviceAccountRaw && serviceAccountRaw.trim()) {
        const trimmed = serviceAccountRaw.trim();
        const decoded = trimmed.startsWith("{")
          ? trimmed
          : Buffer.from(trimmed, "base64").toString("utf8");
        credentialObj = JSON.parse(decoded);
      } else if (credentialsPath && credentialsPath.trim()) {
        const raw = await fs.readFile(credentialsPath.trim(), "utf8");
        credentialObj = JSON.parse(raw);
      }
    } catch (err) {
      this.reason = `Failed to parse Firebase service account: ${err.message}`;
      return this;
    }

    if (!credentialObj) {
      this.reason = "FCM_SERVICE_ACCOUNT / GOOGLE_APPLICATION_CREDENTIALS not configured (API polling fallback active).";
      return this;
    }

    try {
      const admin = await import("firebase-admin");
      const { initializeApp, cert, getApps } = admin.app ? admin : admin.default;
      const { getFirestore } = await import("firebase-admin/firestore");
      const { getMessaging } = await import("firebase-admin/messaging");

      const appList = getApps();
      this.app =
        appList.length > 0
          ? appList[0]
          : initializeApp({
              credential: cert(credentialObj),
              projectId: projectId || credentialObj.project_id,
            });
      this.firestore = databaseId ? getFirestore(this.app, databaseId) : getFirestore(this.app);
      this.messaging = getMessaging(this.app);
      this.enabled = true;
      this.reason = "Connected to Firestore & FCM.";
    } catch (err) {
      this.enabled = false;
      this.reason = `Firebase Admin SDK unavailable (${err.message}); API polling fallback active.`;
    }
    return this;
  }

  async syncCollectionDoc(collection, docId, payload) {
    if (!this.enabled || !this.firestore || !docId) return { synced: false };
    try {
      await this.firestore.collection(collection).doc(String(docId)).set(payload, { merge: true });
      return { synced: true };
    } catch (err) {
      return { synced: false, error: err.message };
    }
  }

  async deleteCollectionDoc(collection, docId) {
    if (!this.enabled || !this.firestore || !docId) return { synced: false };
    try {
      await this.firestore.collection(collection).doc(String(docId)).delete();
      return { synced: true };
    } catch (err) {
      return { synced: false, error: err.message };
    }
  }

  async sendPushNotification({ type, title, body, data = {}, topic = "drx_announcements", tokens = [] }) {
    if (!this.enabled || !this.messaging) {
      return { dispatched: false, reason: this.reason, sentCount: 0 };
    }
    const stringData = Object.fromEntries(
      Object.entries({ type, ...data }).map(([k, v]) => [String(k), String(v ?? "")])
    );
    let sentCount = 0;
    try {
      await this.messaging.send({
        topic,
        notification: { title: String(title).slice(0, 120), body: String(body).slice(0, 240) },
        data: stringData,
        android: { priority: type === "IMPORTANT_ALERT" || type === "MAINTENANCE_STARTED" ? "high" : "normal" },
      });
      sentCount += 1;
    } catch {
      // Topic broadcast is optional if tokens are used directly
    }

    const validTokens = tokens.filter((t) => typeof t === "string" && t.length > 10);
    if (validTokens.length > 0) {
      try {
        const res = await this.messaging.sendEachForMulticast({
          tokens: validTokens.slice(0, 500),
          notification: { title: String(title).slice(0, 120), body: String(body).slice(0, 240) },
          data: stringData,
        });
        sentCount += res.successCount || 0;
      } catch (err) {
        return { dispatched: sentCount > 0, sentCount, error: err.message };
      }
    }
    return { dispatched: sentCount > 0, sentCount };
  }
}

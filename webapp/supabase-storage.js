// Zero-dependency Supabase Storage REST client for the Print Easy Web App.
// Reads config from window.PRINTEASY_SUPABASE (webapp/supabase-config.js).

export function getSupabaseConfig() {
  const cfg = (typeof window !== "undefined" && window.PRINTEASY_SUPABASE) || {};
  const url = String(cfg.url || "").trim().replace(/\/+$/, "");
  const anonKey = String(cfg.anonKey || "").trim();
  const bucket = String(cfg.bucket || "printeasy-files").trim() || "printeasy-files";
  const configured =
    url.startsWith("https://") &&
    !url.toUpperCase().includes("YOUR_SUPABASE") &&
    anonKey.length > 10 &&
    !anonKey.toUpperCase().includes("YOUR_SUPABASE");
  return { url, anonKey, bucket, configured };
}

function encodeObjectPath(path) {
  return String(path || "")
    .replace(/^\/+/, "")
    .split("/")
    .map((part) => encodeURIComponent(part))
    .join("/");
}

export function getPublicFileUrl(objectPath) {
  const { url, bucket } = getSupabaseConfig();
  return `${url}/storage/v1/object/public/${encodeURIComponent(bucket)}/${encodeObjectPath(objectPath)}`;
}

export async function listSupabaseFiles(prefix = "") {
  const { url, anonKey, bucket, configured } = getSupabaseConfig();
  if (!configured) throw new Error("Supabase Storage is not configured yet.");
  const res = await fetch(`${url}/storage/v1/object/list/${encodeURIComponent(bucket)}`, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${anonKey}`,
      apikey: anonKey,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      prefix: String(prefix || "").replace(/^\/+|\/+$/g, ""),
      limit: 100,
      offset: 0,
      sortBy: { column: "updated_at", order: "desc" },
    }),
  });
  if (!res.ok) {
    const errText = await res.text().catch(() => "");
    throw new Error(`Could not list cloud files (HTTP ${res.status}): ${errText || "Check bucket policy"}`);
  }
  const items = await res.json();
  if (!Array.isArray(items)) return [];
  const cleanPrefix = String(prefix || "").replace(/^\/+|\/+$/g, "");
  return items
    .filter((it) => it && it.name && it.name !== ".emptyFolderPlaceholder")
    .map((it) => {
      const fullPath = cleanPrefix ? `${cleanPrefix}/${it.name}` : it.name;
      return {
        name: it.name,
        path: fullPath,
        size: Number(it.metadata?.size || 0),
        mimeType: String(it.metadata?.mimetype || "application/octet-stream"),
        updatedAt: it.updated_at || it.created_at || "",
        publicUrl: getPublicFileUrl(fullPath),
      };
    });
}

export async function uploadSupabaseFile(file, prefix = "") {
  const { url, anonKey, bucket, configured } = getSupabaseConfig();
  if (!configured) throw new Error("Supabase Storage is not configured yet.");
  const safeName = `${Date.now()}_${String(file.name || "document").replace(/[^\w.\-() ]+/g, "_")}`;
  const cleanPrefix = String(prefix || "").replace(/^\/+|\/+$/g, "");
  const fullPath = cleanPrefix ? `${cleanPrefix}/${safeName}` : safeName;
  const res = await fetch(
    `${url}/storage/v1/object/${encodeURIComponent(bucket)}/${encodeObjectPath(fullPath)}`,
    {
      method: "POST",
      headers: {
        Authorization: `Bearer ${anonKey}`,
        apikey: anonKey,
        "Content-Type": file.type || "application/octet-stream",
        "x-upsert": "true",
      },
      body: file,
    }
  );
  if (!res.ok) {
    const errText = await res.text().catch(() => "");
    throw new Error(`Upload failed (HTTP ${res.status}): ${errText || "Check bucket policies"}`);
  }
  return {
    name: safeName,
    path: fullPath,
    size: Number(file.size || 0),
    mimeType: file.type || "application/octet-stream",
    updatedAt: new Date().toISOString(),
    publicUrl: getPublicFileUrl(fullPath),
  };
}

export async function deleteSupabaseFile(objectPath) {
  const { url, anonKey, bucket, configured } = getSupabaseConfig();
  if (!configured) throw new Error("Supabase Storage is not configured yet.");
  const res = await fetch(`${url}/storage/v1/object/${encodeURIComponent(bucket)}`, {
    method: "DELETE",
    headers: {
      Authorization: `Bearer ${anonKey}`,
      apikey: anonKey,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ prefixes: [String(objectPath || "").replace(/^\/+/, "")] }),
  });
  if (!res.ok) {
    const errText = await res.text().catch(() => "");
    throw new Error(`Delete failed (HTTP ${res.status}): ${errText}`);
  }
}

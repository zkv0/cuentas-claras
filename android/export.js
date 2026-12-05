// Dentro de la APK, el selector de documentos de Android recibe las descargas blob.
(() => {
  let pending;
  document.addEventListener('click', async event => {
    const link = event.target.closest('a[download]');
    if (!link || !link.href.startsWith('blob:')) return;
    event.preventDefault();
    if (pending) return;
    try {
      pending = await (await fetch(link.href)).blob();
      if (prompt('cc-export/open', JSON.stringify([pending.type, link.download])) !== 'ok') pending = null;
    } catch {
      pending = null;
      alert('No se pudo preparar el archivo.');
    }
  }, true);

  window.finishAndroidExport = async accepted => {
    const blob = pending;
    try {
      if (!accepted || !blob) return;
      for (let start = 0; start < blob.size; start += 32768) {
        const bytes = new Uint8Array(await blob.slice(start, start + 32768).arrayBuffer());
        if (prompt('cc-export/write', btoa(String.fromCharCode(...bytes))) !== 'ok') return;
      }
    } finally {
      if (accepted) prompt('cc-export/close', '');
      pending = null;
    }
  };
})();

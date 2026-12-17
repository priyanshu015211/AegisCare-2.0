import { api } from '../api/client';

// The provider receives content only after an explicit user action.
export function enableDictation(button: HTMLButtonElement, status: HTMLElement,
  field: HTMLTextAreaElement, submit: HTMLButtonElement, signal: AbortSignal) {
  const mimeType = 'audio/webm;codecs=opus';
  if (!navigator.mediaDevices?.getUserMedia || !window.MediaRecorder?.isTypeSupported(mimeType)) {
    button.disabled = true;
    status.textContent = 'This browser does not support WebM recording. Type symptoms instead.';
    return;
  }
  let recorder: MediaRecorder | undefined;
  let stream: MediaStream | undefined;
  let timer: number | undefined;
  function release() {
    window.clearTimeout(timer);
    stream?.getTracks().forEach(track => track.stop());
    stream = undefined;
  }
  function cancel() {
    if (recorder) {
      recorder.onstop = null;
      if (recorder.state === 'recording') recorder.stop();
      recorder = undefined;
    }
    release();
    button.textContent = 'Dictate';
    button.disabled = submit.disabled = false;
  }
  signal.addEventListener('abort', cancel, { once: true });
  window.addEventListener('pagehide', cancel, { signal });

  button.onclick = async () => {
    if (recorder?.state === 'recording') {
      button.disabled = true;
      recorder.stop();
      return;
    }
    if (!window.confirm('Send a recording of up to 30 seconds to Google Cloud for transcription? Use synthetic examples only.')) return;
    button.disabled = submit.disabled = true;
    try {
      stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      if (signal.aborted || !button.isConnected) { release(); return; }
      const chunks: Blob[] = [];
      recorder = new MediaRecorder(stream, { mimeType });
      recorder.ondataavailable = event => { if (event.data.size) chunks.push(event.data); };
      recorder.onerror = () => { cancel(); status.textContent = 'Recording stopped. Type symptoms instead.'; };
      recorder.onstop = async () => {
        release();
        recorder = undefined;
        if (signal.aborted) return;
        button.disabled = true;
        button.textContent = 'Dictate';
        status.textContent = 'Transcribing…';
        try {
          const { transcript } = await api.transcribeAudio(new Blob(chunks, { type: mimeType }), signal);
          if (signal.aborted) return;
          if (transcript) {
            field.value = [field.value.trim(), transcript].filter(Boolean).join(', ');
            field.dispatchEvent(new Event('input', { bubbles: true }));
          }
          status.textContent = transcript ? 'Check the text and separate symptoms with commas.' : 'No speech detected.';
        } catch {
          status.textContent = 'Transcription unavailable. You can still type symptoms.';
        } finally { cancel(); }
      };
      recorder.start();
      button.textContent = 'Stop recording';
      button.disabled = false;
      status.textContent = 'Recording for up to 30 seconds…';
      timer = window.setTimeout(() => { if (recorder?.state === 'recording') recorder.stop(); }, 30_000);
    } catch {
      cancel();
      status.textContent = 'Microphone unavailable. You can still type symptoms.';
    }
  };
}

export function enablePlayback(button: HTMLButtonElement, status: HTMLElement, text: string, signal: AbortSignal) {
  let audio: HTMLAudioElement | undefined;
  let url: string | undefined;
  function stop() {
    audio?.pause();
    audio = undefined;
    if (url) URL.revokeObjectURL(url);
    url = undefined;
    button.textContent = 'Read aloud';
    status.textContent = '';
  }
  signal.addEventListener('abort', stop, { once: true });
  window.addEventListener('pagehide', stop, { signal });
  button.onclick = async () => {
    if (audio) { stop(); return; }
    if (!window.confirm('Send the displayed explanation and follow-up to Google Cloud for speech playback?')) return;
    button.disabled = true;
    status.textContent = 'Preparing audio…';
    try {
      const blob = await api.synthesizeSpeech(text, signal);
      if (signal.aborted || !button.isConnected) return;
      url = URL.createObjectURL(blob);
      audio = new Audio(url);
      audio.onended = stop;
      audio.onerror = stop;
      await audio.play();
      if (audio) { button.textContent = 'Stop playback'; status.textContent = ''; }
    } catch {
      stop();
      status.textContent = 'Speech playback is unavailable.';
    } finally { button.disabled = false; }
  };
}

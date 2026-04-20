import { Injectable } from '@angular/core';
import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Observable, BehaviorSubject } from 'rxjs';
import { environment } from '../../environments/environment';

export interface TranscribeResponse {
  transcript: string;
  languageCode: string;
  source: string;
}

export interface DrugEntry {
  drugName: string;
  dosage: string;
  frequency: string;
  duration: string;
  instructions: string;
}

export interface ExtractResponse {
  rawText: string;
  drugs: DrugEntry[];
  confidence: string;
  notes: string | null;
}

export type RecordingState = 'idle' | 'recording' | 'processing' | 'done' | 'error';

// ── Sarvam AI config ─────────────────────────────────────────────────────────
// Calling Sarvam directly from the browser avoids backend format issues.
// Sarvam's CORS policy allows browser requests.
const SARVAM_API_KEY  = 'sk_9ya9vmgk_POfDXWriZCRQeQSwTgpweMJf';
const SARVAM_STT_URL  = 'https://api.sarvam.ai/speech-to-text-translate';

@Injectable({ providedIn: 'root' })
export class VoiceService {
  private apiUrl = environment.apiUrl + '/voice';

  // ─── Reactive state ────────────────────────────────────────────────────────
  private _state = new BehaviorSubject<RecordingState>('idle');
  state$ = this._state.asObservable();

  private _transcript = new BehaviorSubject<string>('');
  transcript$ = this._transcript.asObservable();

  private _error = new BehaviorSubject<string | null>(null);
  error$ = this._error.asObservable();

  // ─── MediaRecorder internals ───────────────────────────────────────────────
  private mediaRecorder: MediaRecorder | null = null;
  private audioChunks: Blob[] = [];
  private stream: MediaStream | null = null;

  constructor(private http: HttpClient) {}

  // ─── Public API ───────────────────────────────────────────────────────────

  async startRecording(): Promise<void> {
    this._error.next(null);
    this._transcript.next('');
    this.audioChunks = [];

    try {
      this.stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      this._state.next('recording');

      const mimeType = this.getSupportedMimeType();
      console.log('[VoiceService] Recording with MIME type:', mimeType);

      this.mediaRecorder = new MediaRecorder(this.stream, { mimeType });
      this.mediaRecorder.ondataavailable = (e) => {
        if (e.data && e.data.size > 0) this.audioChunks.push(e.data);
      };
      this.mediaRecorder.start(250);

    } catch (err: any) {
      const msg = err?.name === 'NotAllowedError'
        ? 'Microphone access denied. Please allow microphone and try again.'
        : 'Could not start microphone: ' + (err?.message || err);
      this._error.next(msg);
      this._state.next('error');
      throw err;
    }
  }

  async stopRecordingAndTranscribe(): Promise<TranscribeResponse> {
    return new Promise((resolve, reject) => {
      if (!this.mediaRecorder || this.mediaRecorder.state === 'inactive') {
        reject(new Error('No recording in progress'));
        return;
      }

      this.mediaRecorder.onstop = async () => {
        this.stream?.getTracks().forEach(t => t.stop());
        this._state.next('processing');

        const mimeType = this.getSupportedMimeType();
        const audioBlob = new Blob(this.audioChunks, { type: mimeType });
        console.log('[VoiceService] Audio blob:', audioBlob.size, 'bytes,', mimeType);

        // ── Strategy 1: Call Sarvam AI DIRECTLY from browser ────────────────
        try {
          const result = await this.callSarvamDirect(audioBlob, mimeType);
          this._transcript.next(result.transcript);
          this._state.next('done');
          resolve(result);
          return;
        } catch (sarvamErr: any) {
          console.warn('[VoiceService] Direct Sarvam call failed:', sarvamErr?.message);
        }

        // ── Strategy 2: Send audio to our Spring Boot backend ────────────────
        try {
          const result = await this.sendToBackend(audioBlob, mimeType);
          this._transcript.next(result.transcript);
          this._state.next('done');
          resolve(result);
          return;
        } catch (backendErr: any) {
          console.warn('[VoiceService] Backend transcription failed:', backendErr?.message);
        }

        // ── Strategy 3: Browser Web Speech API (no audio upload needed) ──────
        try {
          console.log('[VoiceService] Trying Web Speech API fallback...');
          const text = await this.webSpeechFallback();
          const result: TranscribeResponse = { transcript: text, languageCode: 'hi-IN', source: 'browser' };
          this._transcript.next(text);
          this._state.next('done');
          resolve(result);
          return;
        } catch (fallbackErr: any) {
          console.error('[VoiceService] All transcription methods failed');
          this._error.next('Transcription failed. Please type your prescription manually below.');
          this._state.next('error');
          reject(new Error('All transcription strategies failed'));
        }
      };

      this.mediaRecorder.stop();
    });
  }

  extractPrescription(transcript: string): Observable<ExtractResponse> {
    return this.http.post<ExtractResponse>(
      `${this.apiUrl}/extract`,
      { transcript },
      { withCredentials: true }
    );
  }

  downloadPdf(prescription: ExtractResponse): Observable<Blob> {
    return this.http.post(
      `${this.apiUrl}/pdf`,
      prescription,
      {
        responseType: 'blob',
        headers: new HttpHeaders({ 'Content-Type': 'application/json' }),
        withCredentials: true
      }
    );
  }

  reset(): void {
    this._state.next('idle');
    this._transcript.next('');
    this._error.next(null);
    this.audioChunks = [];
    if (this.mediaRecorder && this.mediaRecorder.state !== 'inactive') {
      try { this.mediaRecorder.stop(); } catch {}
    }
    this.mediaRecorder = null;
    this.stream?.getTracks().forEach(t => t.stop());
    this.stream = null;
  }

  // ─── Private: Strategy 1 — Call Sarvam directly from browser ─────────────

  private async callSarvamDirect(blob: Blob, mimeType: string): Promise<TranscribeResponse> {
    // Strip ;codecs=... suffix — Sarvam only accepts clean MIME types like audio/webm, audio/ogg
    const cleanMime = mimeType.split(';')[0].trim();   // audio/webm;codecs=opus → audio/webm
    const ext = this.getExtension(cleanMime);

    // Re-create blob with clean MIME so FormData sends correct Content-Type
    const cleanBlob = new Blob([blob], { type: cleanMime });

    const formData = new FormData();
    formData.append('file', cleanBlob, `recording.${ext}`);
    formData.append('language_code', 'hi-IN');
    formData.append('model', 'saaras:v2.5');     // latest Sarvam STT-translate model

    console.log('[VoiceService] Calling Sarvam directly:', SARVAM_STT_URL, ext);

    const response = await fetch(SARVAM_STT_URL, {
      method: 'POST',
      headers: { 'api-subscription-key': SARVAM_API_KEY },
      body: formData
    });

    if (!response.ok) {
      const errText = await response.text();
      console.error('[VoiceService] Sarvam direct error:', response.status, errText);
      throw new Error(`Sarvam ${response.status}: ${errText}`);
    }

    const data = await response.json();
    console.log('[VoiceService] Sarvam direct success:', data);

    const transcript = data.transcript || data.text || '';
    if (!transcript) throw new Error('Sarvam returned empty transcript');

    return {
      transcript,
      languageCode: data.language_code || 'hi-IN',
      source: 'sarvam-direct'
    };
  }

  // ─── Private: Strategy 2 — Send via Spring Boot backend ──────────────────

  private sendToBackend(blob: Blob, mimeType: string): Promise<TranscribeResponse> {
    const ext = this.getExtension(mimeType);
    const formData = new FormData();
    formData.append('audio', blob, `recording.${ext}`);

    return new Promise((resolve, reject) => {
      this.http.post<TranscribeResponse>(
        `${this.apiUrl}/transcribe`,
        formData,
        { withCredentials: true }
      ).subscribe({ next: resolve, error: reject });
    });
  }

  // ─── Private: Strategy 3 — Web Speech API ─────────────────────────────────

  private webSpeechFallback(): Promise<string> {
    return new Promise((resolve, reject) => {
      const SR = (window as any).SpeechRecognition || (window as any).webkitSpeechRecognition;
      if (!SR) { reject(new Error('Web Speech API not supported')); return; }

      const rec = new SR();
      rec.lang = 'hi-IN';
      rec.continuous = false;
      rec.interimResults = false;

      const t = setTimeout(() => { rec.stop(); reject(new Error('timeout')); }, 8000);

      rec.onresult = (e: any) => {
        clearTimeout(t);
        resolve(e.results[0][0].transcript);
      };
      rec.onerror = (e: any) => {
        clearTimeout(t);
        reject(new Error('Speech recognition error: ' + e.error));
      };
      rec.start();
    });
  }

  // ─── Helpers ──────────────────────────────────────────────────────────────

  private getSupportedMimeType(): string {
    // Return CLEAN mime types without ;codecs=... suffix
    // Sarvam API strictly rejects audio/webm;codecs=opus — needs audio/webm
    const candidates = [
      { full: 'audio/ogg;codecs=opus', clean: 'audio/ogg' },
      { full: 'audio/webm;codecs=opus', clean: 'audio/webm' },
      { full: 'audio/webm', clean: 'audio/webm' },
      { full: 'audio/ogg', clean: 'audio/ogg' }
    ];
    const found = candidates.find(c => MediaRecorder.isTypeSupported(c.full));
    return found ? found.clean : 'audio/webm'; // always return clean type
  }

  private getExtension(mimeType: string): string {
    const base = mimeType.split(';')[0].trim();
    if (base.includes('ogg'))  return 'ogg';
    if (base.includes('wav'))  return 'wav';
    if (base.includes('mp3') || base.includes('mpeg')) return 'mp3';
    return 'webm';
  }
}

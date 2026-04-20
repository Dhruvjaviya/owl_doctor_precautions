import { Component, OnInit, OnDestroy } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Subscription } from 'rxjs';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonModule } from '@angular/material/button';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import {
  VoiceService,
  ExtractResponse,
  DrugEntry,
  RecordingState
} from '../../services/voice.service';

@Component({
  selector: 'app-voice-prescription',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    MatIconModule,
    MatButtonModule,
    MatProgressSpinnerModule,
    MatTooltipModule,
    MatSnackBarModule
  ],
  templateUrl: './voice-prescription.component.html',
  styleUrl: './voice-prescription.component.scss'
})
export class VoicePrescriptionComponent implements OnInit, OnDestroy {

  // ─── Reactive state ────────────────────────────────────────────────────────
  recordingState: RecordingState = 'idle';
  transcript = '';
  error: string | null = null;
  prescription: ExtractResponse | null = null;
  isExtracting = false;
  isDownloading = false;

  // ─── Editable fields (bound to mat-form-fields) ────────────────────────────
  editableDrugs: DrugEntry[] = [];
  today = new Date();

  private subs = new Subscription();

  constructor(
    private voiceService: VoiceService,
    private snackBar: MatSnackBar
  ) {}

  ngOnInit(): void {
    this.subs.add(
      this.voiceService.state$.subscribe(s => {
        this.recordingState = s;
        if (s === 'done' && !this.transcript) {
          // transcript updated separately
        }
      })
    );
    this.subs.add(
      this.voiceService.transcript$.subscribe(t => {
        this.transcript = t;
        if (t && this.recordingState === 'done') {
          this.autoExtract(t);
        }
      })
    );
    this.subs.add(
      this.voiceService.error$.subscribe(e => {
        this.error = e;
      })
    );
  }

  ngOnDestroy(): void {
    this.subs.unsubscribe();
    this.voiceService.reset();
  }

  // ─── Mic button handler ───────────────────────────────────────────────────

  async onMicClick(): Promise<void> {
    if (this.recordingState === 'recording') {
      await this.voiceService.stopRecordingAndTranscribe();
    } else {
      this.prescription = null;
      this.editableDrugs = [];
      this.error = null;
      await this.voiceService.startRecording();
    }
  }

  // ─── Auto-extract after transcription ────────────────────────────────────

  private autoExtract(text: string): void {
    this.isExtracting = true;
    this.voiceService.extractPrescription(text).subscribe({
      next: (res) => {
        this.prescription = res;
        this.editableDrugs = res.drugs.map(d => ({ ...d })); // mutable copy
        this.isExtracting = false;
      },
      error: (err) => {
        console.error('Extract failed', err);
        this.error = 'Failed to extract prescription. Please try again.';
        this.isExtracting = false;
      }
    });
  }

  // ─── Manual re-extract ────────────────────────────────────────────────────

  onReExtract(): void {
    if (this.transcript) {
      this.autoExtract(this.transcript);
    }
  }

  // ─── PDF download ─────────────────────────────────────────────────────────

  onDownloadPdf(): void {
    if (!this.prescription) return;

    // Use editable values from UI
    const payload: ExtractResponse = {
      ...this.prescription,
      drugs: this.editableDrugs
    };

    this.isDownloading = true;
    this.voiceService.downloadPdf(payload).subscribe({
      next: (blob) => {
        const url = window.URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = `prescription_${new Date().toISOString().slice(0, 10)}.pdf`;
        a.click();
        window.URL.revokeObjectURL(url);
        this.isDownloading = false;
        this.snackBar.open('PDF downloaded successfully', 'Close', {
          duration: 3000,
          panelClass: ['snack-success']
        });
      },
      error: () => {
        this.isDownloading = false;
        this.snackBar.open('Failed to generate PDF. Please try again.', 'Close', {
          duration: 4000,
          panelClass: ['snack-error']
        });
      }
    });
  }

  // ─── Reset ────────────────────────────────────────────────────────────────

  onReset(): void {
    this.voiceService.reset();
    this.prescription = null;
    this.editableDrugs = [];
    this.transcript = '';
    this.error = null;
    this.isExtracting = false;
    this.isDownloading = false;
  }

  // ─── Add / remove drug rows ───────────────────────────────────────────────

  addDrugRow(): void {
    this.editableDrugs.push({
      drugName: '',
      dosage: '',
      frequency: '',
      duration: '',
      instructions: ''
    });
  }

  removeDrugRow(index: number): void {
    this.editableDrugs.splice(index, 1);
  }

  // ─── Template helpers ─────────────────────────────────────────────────────

  get isRecording(): boolean { return this.recordingState === 'recording'; }
  get isProcessing(): boolean { return this.recordingState === 'processing'; }
  get hasPrescription(): boolean { return !!this.prescription && this.editableDrugs.length > 0; }

  confidenceClass(conf: string): string {
    return conf === 'HIGH' ? 'conf-high' : conf === 'MEDIUM' ? 'conf-medium' : 'conf-low';
  }

  confidenceIcon(conf: string): string {
    return conf === 'HIGH' ? 'check_circle' : conf === 'MEDIUM' ? 'radio_button_checked' : 'error_outline';
  }
}

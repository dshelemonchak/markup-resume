import { ChangeDetectionStrategy, Component } from '@angular/core';
import { Button } from '../../ui/button/button';
import { GlassPanel } from '../../ui/glass-panel/glass-panel';
import { GlassTuner } from '../../ui/glass-tuner/glass-tuner';

/** Temporary page showing UI building blocks while the real screens are built. */
@Component({
  selector: 'mr-playground',
  imports: [Button, GlassPanel, GlassTuner],
  templateUrl: './playground.html',
  styleUrl: './playground.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Playground {}

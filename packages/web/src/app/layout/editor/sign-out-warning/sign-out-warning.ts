import { ChangeDetectionStrategy, Component, output, viewChild } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { Button } from '../../../ui/button/button';
import { Dialog } from '../../../ui/dialog/dialog';

@Component({
  selector: 'mr-sign-out-warning',
  imports: [Button, Dialog, TranslocoPipe],
  templateUrl: './sign-out-warning.html',
  styleUrl: './sign-out-warning.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SignOutWarning {
  readonly confirmed = output();

  private readonly dialog = viewChild.required(Dialog);

  open(): void {
    this.dialog().open();
  }

  protected keep(): void {
    this.dialog().close();
  }

  protected discard(): void {
    this.dialog().close();
    this.confirmed.emit();
  }
}

import { Directive, ElementRef, inject, input, output } from '@angular/core';

export function completesLeftEdgeBack(startX: number, horizontal: number, vertical: number): boolean {
  return startX >= 0 && startX <= 24 && horizontal >= 48 && Math.abs(vertical) <= horizontal * 0.5;
}

/** Edge-only navigation. It never prevents vertical scrolling or interior swipes. */
@Directive({
  selector: '[appEdgeBack]', standalone: true,
  host: { '(pointerdown)': 'start($event)', '(pointerup)': 'end($event)', '(pointercancel)': 'cancel()' }
})
export class EdgeBackDirective {
  readonly edgeBackEnabled = input(true);
  readonly edgeBack = output<void>();
  private readonly element = inject(ElementRef<HTMLElement>);
  private touch: {id: number; x: number; y: number} | null = null;
  start(event: PointerEvent): void {
    this.touch = null;
    if (!this.edgeBackEnabled() || event.pointerType === 'mouse') return;
    const localX = event.clientX - this.element.nativeElement.getBoundingClientRect().left;
    if (localX >= 0 && localX <= 24) this.touch = {id:event.pointerId,x:event.clientX,y:event.clientY};
  }
  end(event: PointerEvent): void {
    const start=this.touch; this.touch=null;
    if (!start || event.pointerId !== start.id || !this.edgeBackEnabled()) return;
    const localX=start.x-this.element.nativeElement.getBoundingClientRect().left;
    if (completesLeftEdgeBack(localX,event.clientX-start.x,event.clientY-start.y)) {
      event.stopPropagation(); this.edgeBack.emit();
    }
  }
  cancel(): void { this.touch=null; }
}

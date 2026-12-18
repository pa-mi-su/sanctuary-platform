import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { EdgeBackDirective, completesLeftEdgeBack } from './edge-back.directive';

@Component({standalone:true, imports:[EdgeBackDirective], template:'<div appEdgeBack [edgeBackEnabled]="enabled" (edgeBack)="backs=backs+1"></div>'})
class TestScreen { enabled=true; backs=0; }

function pointer(target: Element, type: string, x: number, y: number, id=1) {
  const event=new Event(type,{bubbles:true});Object.assign(event,{clientX:x,clientY:y,pointerId:id,pointerType:'touch'});target.dispatchEvent(event);
}
describe('Edge back navigation',()=>{
  it('only accepts short inward edge swipes',()=>{
    expect(completesLeftEdgeBack(0,50,4)).toBe(true);expect(completesLeftEdgeBack(24,48,-20)).toBe(true);
    for(const args of [[80,150,0],[0,20,0],[0,60,100],[0,-70,0]]) expect(completesLeftEdgeBack(...args as [number,number,number])).toBe(false);
  });
  it('returns once and ignores cancelled, vertical, interior and disabled gestures',()=>{
    const f=TestBed.createComponent(TestScreen);f.detectChanges();const el=f.nativeElement.querySelector('div');
    pointer(el,'pointerdown',1,40);pointer(el,'pointerup',55,45);expect(f.componentInstance.backs).toBe(1);
    pointer(el,'pointerdown',1,40);pointer(el,'pointercancel',40,40);pointer(el,'pointerup',90,40);expect(f.componentInstance.backs).toBe(1);
    pointer(el,'pointerdown',1,40);pointer(el,'pointerup',60,180);expect(f.componentInstance.backs).toBe(1);
    pointer(el,'pointerdown',100,40);pointer(el,'pointerup',190,40);expect(f.componentInstance.backs).toBe(1);
    f.componentInstance.enabled=false;f.detectChanges();pointer(el,'pointerdown',1,40);pointer(el,'pointerup',80,40);expect(f.componentInstance.backs).toBe(1);f.destroy();
  });
});

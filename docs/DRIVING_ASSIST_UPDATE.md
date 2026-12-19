# Create: Roads 3.0.0-dev6-universal.5

## Conventional Steering Assist

Enter a conventional lane and enable Steering Assist in the vehicle menu. Once lane lock is active, the vehicle passes through spline roadside obstacles such as barriers, guardrails and streetlight posts. A linked trailer follows the tractor's collision state. Switching assist off restores roadside obstacle collisions. Road decks, sidewalks, curbs and ordinary Minecraft blocks remain solid. Players and manually driven cars still collide with the roadside décor.

## Magnetic traffic

Magnetic roads support right-hand traffic in both directions by default. Press A or D to change one lane at a time with Steering Assist active. Under magnetic grip, the lane boundary keeps vehicles on their side even when the median marking is hidden. A one-lane track is shared both ways. On constant-width roads with an odd lane count, use **Road Hammer → Road Shape → Extra lane** to give the spare lane to A → B or B → A. A changing-width link uses its continuing lanes to set the median. Junction turns can cross the center and return to the outgoing track's permitted side.

## Installation

Use the same build on both client and server. This version uses protocol 37 for the synchronized vehicle collision flag. Existing tracks use A → B for the spare lane unless edited. Existing worlds load in place.

## Verification

All 415 unit tests and 101 required dedicated NeoForge GameTests passed. The tests cover odd-lane assignment and save round trips, lane lock on a conventional curve with a solid roadside barrier, normal road and block collision, and magnetic lane changes in both directions with the median paint hidden. Independent remote clients and the exact Youer deployment were untested.

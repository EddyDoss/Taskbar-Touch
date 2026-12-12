/** FIFO par fenêtre parente : deux onglets du même parent ne se déplacent pas en concurrence.
 * Les fenêtres différentes restent indépendantes. Pas d'attente globale ni de file illimitée. */
export class WindowCommandQueue {
  #tails = new Map();
  #pending = 0;
  constructor(limit = 128) { this.limit = limit; }
  run(windowId, execute) {
    if (this.#pending >= this.limit) return Promise.reject(new Error('Trop de commandes en attente'));
    this.#pending++;
    const prior = this.#tails.get(windowId) || Promise.resolve();
    const result = prior.catch(() => {}).then(execute);
    const tail = result.then(() => {}, () => {}).finally(() => {
      this.#pending--;
      if (this.#tails.get(windowId) === tail) this.#tails.delete(windowId);
    });
    this.#tails.set(windowId, tail);
    return result;
  }
}

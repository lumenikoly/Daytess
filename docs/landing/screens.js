const viewer = document.querySelector("#viewer");

if (typeof viewer.showModal === "function") {
  const image = document.querySelector("#viewer-image");
  const title = document.querySelector("#viewer-title");

  for (const link of document.querySelectorAll("a[data-screen]")) {
    link.addEventListener("click", (event) => {
      if (event.ctrlKey || event.metaKey || event.shiftKey || event.altKey || event.button !== 0) return;
      event.preventDefault();
      title.textContent = link.dataset.screen;
      image.alt = link.dataset.description || link.querySelector("img").alt;
      image.src = link.href;
      viewer.showModal();
    });
  }

  viewer.addEventListener("click", (event) => {
    if (event.target !== viewer) return;
    const box = viewer.getBoundingClientRect();
    if (event.clientX < box.left || event.clientX > box.right || event.clientY < box.top || event.clientY > box.bottom) {
      viewer.close();
    }
  });
}

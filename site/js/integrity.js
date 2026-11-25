// Classic script: injects the import map with Subresource Integrity hashes
// before any module is fetched. Must stay first in <head>.
(function () {
  var base = "https://cdn.jsdelivr.net/gh/crootjs/lib@0.0.42/";
  var hashes = {
    "api.min.js": "sha384-FkrcJYDj82Td9axSh3O+A2TIpwCIg67PsrurLGMr5vk4KnL8c+zONZlBbaMEU0Cy",
    "storage.min.js": "sha384-I68UpwZkgCfB4R68KBk7oSjwdRZqI+8zHf73gCvG+J2YFk5fxD3kBQjgt45dGk0Z",
    "element.min.js": "sha384-6N+HI8HAMAoIP/QFZna5dQ5InvK/mipiijjWEWJIiJOX/simqIO4fLvZSQMbUp9f",
    "toast.min.js": "sha384-F6CVYciiH723TqgIYwzLHsrZWnFHw3sVXzcsyeP9XEzVHFL/CHvZDfYeFpdQ6is1"
  };

  var map = {
    imports: {
      "croot/api": base + "api.min.js",
      "croot/element": base + "element.min.js",
      "croot/toast": base + "toast.min.js",
      "croot/storage": base + "storage.min.js"
    },
    integrity: {}
  };
  Object.keys(hashes).forEach(function (file) {
    map.integrity[base + file] = hashes[file];
  });

  var script = document.createElement("script");
  script.type = "importmap";
  script.textContent = JSON.stringify(map);
  document.currentScript.after(script);
})();

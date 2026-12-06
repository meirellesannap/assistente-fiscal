import '@testing-library/jest-dom/vitest';

// jsdom não implementa a rolagem da janela
window.scrollTo = () => {};

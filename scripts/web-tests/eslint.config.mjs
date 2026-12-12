import js from '@eslint/js';
import globals from 'globals';

export default [
  { files: ['app/src/main/assets/web/app/js/*.js'], ...js.configs.recommended },
  {
    files: ['app/src/main/assets/web/app/js/*.js'],
    languageOptions: {
      ecmaVersion: 2023,
      sourceType: 'module',
      globals: { ...globals.browser, FATHOM_CONFIG: 'readonly', FATHOM_STRINGS: 'readonly', FATHOM_setTheme: 'readonly' },
    },
    rules: {
      eqeqeq: ['error', 'always', { null: 'ignore' }],
      'no-var': 'error',
      'prefer-const': 'error',
      'no-unused-vars': ['error', { args: 'none', caughtErrors: 'none' }],
      'no-empty': ['error', { allowEmptyCatch: true }],
    },
  },
];

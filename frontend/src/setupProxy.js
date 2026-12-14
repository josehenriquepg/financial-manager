const { createProxyMiddleware } = require('http-proxy-middleware');

module.exports = function (app) {
  app.use('/api', (req, res, next) => {
    if (!['127.0.0.1', 'localhost'].includes(req.hostname)) return res.sendStatus(403);
    next();
  }, createProxyMiddleware({ target: 'http://127.0.0.1:8080', changeOrigin: true }));
};

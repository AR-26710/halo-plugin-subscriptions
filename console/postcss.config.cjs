const wrapLayer = require('./postcss.plugin-subscriptions-layer.cjs')

module.exports = {
  plugins: [wrapLayer()],
}

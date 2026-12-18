/**
 * PostCSS 插件：将未分层的 CSS 包装进 @layer halo-plugins.plugin-subscriptions
 */
const postcss = require('postcss')

const TARGET_LAYER = 'halo-plugins.plugin-subscriptions'

module.exports = () => {
  return {
    postcssPlugin: 'halo-plugin-subscriptions-layer-wrap',
    Once(root) {
      if (!root.nodes || root.nodes.length === 0) return

      // 已有 @layer 则跳过
      let hasLayer = false
      root.walkAtRules('layer', () => {
        hasLayer = true
        return false
      })
      if (hasLayer) return

      // 收集所有子节点引用
      const children = root.nodes.slice()

      // 创建空的 @layer at-rule
      const layer = postcss.atRule({
        name: 'layer',
        params: TARGET_LAYER,
        nodes: [],
      })

      // 从 root 移除所有节点并添加到 layer
      children.forEach((node) => {
        root.removeChild(node)
        layer.append(node)
      })

      // 将 layer 添加到 root
      root.append(layer)
    },
  }
}

module.exports.postcss = true

@description('The prefix of each name.')
param prefix string

/*
 * One. Two. Three. Four. Five. Six. Seven.
 */
var url = 'https://example.com/${prefix} // A. B. C. D. E. F. G. Not a comment.'
var script = '''
  // A. B. C. D. E. F. G. Not a comment.
  '''
